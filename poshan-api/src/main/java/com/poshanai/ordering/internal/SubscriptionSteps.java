package com.poshanai.ordering.internal;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.ordering.PauseEnding;
import com.poshanai.ordering.SubscriptionStatus;
import com.poshanai.ordering.WeekPlanned;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regular upkeep of a single subscription: weeks ahead, the end of a pause, the end of the contract. */
@Service
@RequiredArgsConstructor
public class SubscriptionSteps {

    private static final int REMIND_DAYS = 7;

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final WeekPlanner weekPlanner;
    private final WeekClock weekClock;
    private final CoverageService coverageService;
    private final SettingsService settingsService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional
    public void keepUp(UUID subscriptionId) {
        Subscription subscription =
                subscriptionRepository.findByIdForUpdate(subscriptionId).orElseThrow();
        if (!subscription.getStatus().isRunning()) {
            endIfOver(subscription);
            return;
        }
        UUID area = subscription.getAreaId();
        LocalDate firstOpen = weekClock.firstOpenWeek(area);
        if (subscription.getStatus() == SubscriptionStatus.PAUSED) {
            remindOfPauseEnd(subscription);
            if (!firstOpen.isBefore(subscription.getPauseUntil())) {
                subscription.resume(subscription.getPauseUntil());
            }
        }
        int ahead = settingsService.number(BusinessParameter.SCHEDULE_AHEAD_WEEKS, area, weekClock.today(area));
        for (int i = 0; i < ahead; i++) {
            LocalDate week = firstOpen.plusWeeks(i);
            if (subscription.runsIn(week)
                    && serviceWeekRepository
                            .findBySubscriptionIdAndWeek(subscriptionId, week)
                            .isEmpty()) {
                ServiceWeek planned = weekPlanner.plan(subscription, week);
                applicationEventPublisher.publishEvent(new WeekPlanned(
                        Ids.newId(),
                        subscription.getUserId(),
                        coverageService.marketOf(area),
                        week,
                        weekClock.lockOf(planned.getAreaId(), week)));
            }
        }
        endIfOver(subscription);
    }

    /** Plans the open weeks again, because the plan or the customer's wishes have changed. */
    @Transactional
    public void refresh(UUID subscriptionId) {
        Subscription subscription =
                subscriptionRepository.findByIdForUpdate(subscriptionId).orElseThrow();
        if (subscription.getStatus().isRunning()) {
            serviceWeekRepository
                    .findBySubscriptionIdOrderByWeek(subscriptionId)
                    .forEach(week -> weekPlanner.refresh(subscription, week));
        }
    }

    private void remindOfPauseEnd(Subscription subscription) {
        LocalDate until = subscription.getPauseUntil();
        Instant charge = weekClock.chargeOf(subscription.getAreaId(), until);
        if (!subscription.isPauseReminded() && !clock.instant().isBefore(charge.minus(Duration.ofDays(REMIND_DAYS)))) {
            subscription.pauseEndAnnounced();
            applicationEventPublisher.publishEvent(new PauseEnding(
                    Ids.newId(),
                    subscription.getUserId(),
                    coverageService.marketOf(subscription.getAreaId()),
                    until,
                    charge));
        }
    }

    private void endIfOver(Subscription subscription) {
        LocalDate end = subscription.getEndWeek();
        if (end != null && !weekClock.today(subscription.getAreaId()).isBefore(end)) {
            subscription.end(clock.instant());
            auditService.record(
                    AuditAction.SUBSCRIPTION_ENDED,
                    null,
                    subscription.getUserId(),
                    "subscription",
                    subscription.getId(),
                    Map.of("endWeek", end.toString()));
        }
    }
}
