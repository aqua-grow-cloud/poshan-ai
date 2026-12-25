package com.poshanai.fulfilment;

import com.poshanai.fulfilment.internal.Allocator;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.Cases;
import com.poshanai.fulfilment.internal.FulfilmentClock;
import com.poshanai.fulfilment.internal.FulfilmentSteps;
import com.poshanai.fulfilment.internal.WorkCaseRepository;
import com.poshanai.servicearea.AreaView;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The timed work of kitchens. Like the weekly cycle of orders, every step looks at what is due now, so a late, broken
 * or repeated run does no harm, and one failure does not stop the rest.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class FulfilmentCycle {

    private static final Set<BatchStatus> BEFORE_HANDOVER = EnumSet.of(
            BatchStatus.PLANNED,
            BatchStatus.PROPOSED,
            BatchStatus.ACCEPTED,
            BatchStatus.IN_PREPARATION,
            BatchStatus.PREPARED,
            BatchStatus.PACKED);

    private final CoverageService coverageService;
    private final WeekClock weekClock;
    private final FulfilmentClock fulfilmentClock;
    private final BatchRepository batchRepository;
    private final WorkCaseRepository workCaseRepository;
    private final FulfilmentSteps fulfilmentSteps;
    private final Allocator allocator;
    private final Cases cases;
    private final Clock clock;

    @Transactional(propagation = Propagation.NEVER)
    public void run() {
        List<Batch> batches = batchRepository.findByStatusIn(BEFORE_HANDOVER);
        batches.forEach(batch -> attempt(batch.getId(), () -> fulfilmentSteps.checkKitchen(batch.getId())));
        batches.stream()
                .filter(batch -> batch.getStatus() == BatchStatus.PROPOSED
                        && !clock.instant().isBefore(batch.getRespondBy()))
                .forEach(batch -> attempt(batch.getId(), () -> fulfilmentSteps.expire(batch.getId())));
        batchRepository.findByStatusIn(BatchStatus.IN_KITCHEN).stream()
                .filter(batch -> batch.getHeldBy() != null)
                .forEach(batch -> attempt(batch.getId(), () -> fulfilmentSteps.giveUpHeld(batch.getId())));
        for (AreaView area : coverageService.areasForPartners()) {
            LocalDate thisWeek = WeekClock.mondayOf(weekClock.today(area.id()));
            for (LocalDate week : List.of(thisWeek, thisWeek.plusWeeks(1))) {
                if (fulfilmentClock.demandIsFinal(area.id(), week)) {
                    attempt(area.id(), () -> fulfilmentSteps.giveUpLate(area.id(), week));
                    attempt(area.id(), () -> allocator.allocate(area.id(), week));
                }
            }
        }
        workCaseRepository
                .findByClosedAtIsNullOrderByDeadline()
                .forEach(open -> attempt(open.getId(), () -> cases.tidy(open.getId())));
    }

    private static void attempt(UUID about, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            log.error("Timed work failed for {}; it is tried again in the next run", about, e);
        }
    }
}
