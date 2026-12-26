package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.CaseAlert;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.CoverageService;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opens and tidies the queue of everything that threatens confirmed meals. */
@Service
@RequiredArgsConstructor
public class Cases {

    private static final Duration UNATTENDED = Duration.ofMinutes(15);

    private final WorkCaseRepository workCaseRepository;
    private final CaseOutcomes caseOutcomes;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final CoverageService coverageService;
    private final Clock clock;

    /** Opens a case, or adds to the open one about the same thing. */
    @Transactional
    public WorkCase open(NewCase input) {
        Optional<WorkCase> existing = workCaseRepository.findByCaseKeyAndClosedAtIsNull(input.key());
        if (existing.isPresent()) {
            boolean before = existing.get().isCritical();
            existing.get().update(input);
            if (!before && existing.get().isCritical()) {
                alert(existing.get(), false);
            }
            return existing.get();
        }
        WorkCase opened = workCaseRepository.save(new WorkCase(input, clock.instant()));
        if (opened.isCritical()) {
            alert(opened, false);
        }
        return opened;
    }

    /** Closes the case when all its meals are settled, and calls for help when nobody takes a critical one. */
    @Transactional
    public void tidy(UUID caseId) {
        WorkCase open = workCaseRepository.findByIdForUpdate(caseId).orElseThrow();
        if (open.getClosedAt() != null) {
            return;
        }
        if (caseOutcomes.unsettled(open).isEmpty()) {
            open.close("SETTLED", "Every meal has an outcome.", null, clock.instant());
        } else if (open.isCritical()
                && open.getOwnerId() == null
                && open.getEscalatedAt() == null
                && !clock.instant().isBefore(open.getOpenedAt().plus(UNATTENDED))) {
            open.escalated(clock.instant());
            alert(open, true);
        }
    }

    private void alert(WorkCase about, boolean unattended) {
        applicationEventPublisher.publishEvent(new CaseAlert(
                Ids.newId(),
                about.getId(),
                coverageService.marketOf(about.getAreaId()),
                about.getKind(),
                about.getDeadline(),
                unattended));
    }
}
