package com.poshanai.ordering;

import com.poshanai.ordering.internal.Checkout;
import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.ordering.internal.SubscriptionRepository;
import com.poshanai.ordering.internal.SubscriptionSteps;
import com.poshanai.ordering.internal.WeekLocker;
import com.poshanai.ordering.internal.WeekPayment;
import com.poshanai.payment.ChargeService;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The timed work of all subscriptions. Every step looks at what is due now and can be repeated, so a run that was cut
 * off, came late or happens twice does no harm. One subscription that fails does not hold up the others.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class WeeklyCycle {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final SubscriptionSteps subscriptionSteps;
    private final WeekLocker weekLocker;
    private final WeekPayment weekPayment;
    private final Checkout checkout;
    private final ChargeService chargeService;
    private final WeekClock weekClock;
    private final Clock clock;

    @Transactional(propagation = Propagation.NEVER)
    public void run() {
        each(subscriptionRepository.findExpiredCheckouts(clock.instant()), this::finishCheckout);
        each(openWeeksToLock(), weekLocker::lockIfDue);
        each(weeks(WeekStatus.LOCKED), weekPayment::collect);
        each(
                subscriptionRepository.findIdsWithStatus(
                        EnumSet.complementOf(EnumSet.of(SubscriptionStatus.PENDING_PAYMENT, SubscriptionStatus.ENDED))),
                subscriptionSteps::keepUp);
    }

    /** Time to pay is over. A payment that went through at the last moment still counts. */
    private void finishCheckout(UUID subscriptionId) {
        switch (chargeService.close(checkout.firstCharge(subscriptionId))) {
            case SUCCEEDED -> checkout.activate(subscriptionId);
            case CLOSED -> checkout.expire(subscriptionId);
            default -> {
                // The provider did not answer; the next run asks again.
            }
        }
    }

    /** Looks at the clock before taking any lock, so that a week is only touched when its time has come. */
    private List<UUID> openWeeksToLock() {
        return serviceWeekRepository.findByStatusOrderByWeek(WeekStatus.OPEN).stream()
                .filter(week -> weekClock.isLocked(week.getAreaId(), week.getWeek()))
                .map(ServiceWeek::getId)
                .toList();
    }

    private List<UUID> weeks(WeekStatus status) {
        return serviceWeekRepository.findByStatusOrderByWeek(status).stream()
                .map(ServiceWeek::getId)
                .toList();
    }

    private static void each(List<UUID> ids, Consumer<UUID> step) {
        for (UUID id : ids) {
            try {
                step.accept(id);
            } catch (RuntimeException e) {
                log.error("Timed work failed for {}; it is tried again in the next run", id, e);
            }
        }
    }
}
