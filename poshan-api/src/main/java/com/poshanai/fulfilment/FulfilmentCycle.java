package com.poshanai.fulfilment;

import com.poshanai.fulfilment.internal.Allocator;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.BoxRepository;
import com.poshanai.fulfilment.internal.Cases;
import com.poshanai.fulfilment.internal.DeliveryOfferRepository;
import com.poshanai.fulfilment.internal.DeliveryRunRepository;
import com.poshanai.fulfilment.internal.DeliverySteps;
import com.poshanai.fulfilment.internal.FulfilmentClock;
import com.poshanai.fulfilment.internal.FulfilmentSteps;
import com.poshanai.fulfilment.internal.RunPlanner;
import com.poshanai.fulfilment.internal.WorkCaseRepository;
import com.poshanai.servicearea.AreaView;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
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
 * The timed work of kitchens and delivery. Like the weekly cycle of orders, every step looks at what is due now, so a late, broken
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
    private final RunPlanner runPlanner;
    private final DeliverySteps deliverySteps;
    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final BoxRepository boxRepository;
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
                // Kitchens are settled by then, so boxes hardly change any more.
                if (!clock.instant().isBefore(weekClock.deadline(BusinessParameter.FINAL_DECISION, area.id(), week))) {
                    attempt(area.id(), () -> runPlanner.plan(area.id(), week));
                }
            }
        }
        deliver();
        workCaseRepository
                .findByClosedAtIsNullOrderByDeadline()
                .forEach(open -> attempt(open.getId(), () -> cases.tidy(open.getId())));
    }

    private void deliver() {
        boxRepository
                .findByServiceDateLessThanEqualAndStatusIn(
                        LocalDate.now(clock).plusDays(1), EnumSet.of(BoxStatus.OPEN, BoxStatus.PACKED))
                .forEach(box -> attempt(box.getId(), () -> deliverySteps.giveUpBox(box.getId())));
        deliveryOfferRepository
                .findRunsWithExpired(clock.instant())
                .forEach(runId -> attempt(runId, () -> deliverySteps.expireOffers(runId)));
        deliveryRunRepository
                .findByStatusIn(RunStatus.OPEN)
                .forEach(run -> attempt(run.getId(), () -> deliverySteps.check(run.getId())));
    }

    private static void attempt(UUID about, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            log.error("Timed work failed for {}; it is tried again in the next run", about, e);
        }
    }
}
