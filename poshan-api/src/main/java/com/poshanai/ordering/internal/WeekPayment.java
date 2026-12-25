package com.poshanai.ordering.internal;

import com.poshanai.ordering.WeekStatus;
import com.poshanai.payment.ChargeService;
import com.poshanai.payment.ChargeStatus;
import com.poshanai.payment.ChargeView;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Collects the money for locked weeks, tries again after a refusal, and gives the week up when time is over. */
@Service
@RequiredArgsConstructor
public class WeekPayment {

    private final ServiceWeekRepository serviceWeekRepository;
    private final WeekSteps weekSteps;
    private final ChargeService chargeService;
    private final WeekClock weekClock;
    private final SettingsService settingsService;
    private final Clock clock;

    @Transactional(propagation = Propagation.NEVER)
    public void collect(UUID weekId) {
        ServiceWeek week = serviceWeekRepository.findById(weekId).orElse(null);
        if (week == null || week.getStatus() != WeekStatus.LOCKED) {
            return;
        }
        ChargeView charge = chargeService.view(week.getChargeId());
        Instant end = weekClock.deadline(BusinessParameter.PAYMENT_RETRY_END, week.getAreaId(), week.getWeek());
        boolean over = !clock.instant().isBefore(end);
        switch (charge.status()) {
            case SUCCEEDED -> weekSteps.paid(weekId);
            case CLOSED -> weekSteps.unpaid(weekId);
            case CLOSING -> giveUp(week);
            case DECLINED -> {
                if (over || charge.attempts() > retries(week)) {
                    giveUp(week);
                } else if (!clock.instant().isBefore(nextTry(week, charge.attempts(), end))) {
                    collectNow(week);
                }
            }
            // After the end a last look: the customer may have confirmed it in the meantime.
            case ACTION_REQUIRED -> {
                if (collectNow(week) == ChargeStatus.ACTION_REQUIRED && over) {
                    giveUp(week);
                }
            }
            // Unknown outcome: asked again for as long as it takes. After the end an operator may give it up.
            case NEW, IN_PROGRESS -> collectNow(week);
        }
    }

    /** Whether the payment went through; also used when the customer gives another card. */
    @Transactional(propagation = Propagation.NEVER)
    public ChargeStatus collectNow(ServiceWeek week) {
        ChargeStatus status = chargeService.collect(week.getChargeId());
        if (status == ChargeStatus.SUCCEEDED) {
            weekSteps.paid(week.getId());
        } else if (status == ChargeStatus.DECLINED || status == ChargeStatus.ACTION_REQUIRED) {
            weekSteps.announceDecline(week.getId());
        }
        return status;
    }

    @Transactional(propagation = Propagation.NEVER)
    public void giveUp(ServiceWeek week) {
        switch (chargeService.close(week.getChargeId())) {
            case CLOSED -> weekSteps.unpaid(week.getId());
            case SUCCEEDED -> weekSteps.paid(week.getId());
            default -> {
                // The provider did not answer; the next run asks again.
            }
        }
    }

    private int retries(ServiceWeek week) {
        return settingsService.number(
                BusinessParameter.PAYMENT_RETRIES,
                week.getAreaId(),
                week.getWeek().minusWeeks(1));
    }

    /** The retries are spread evenly over the time between the lock and the end. */
    private Instant nextTry(ServiceWeek week, int attempts, Instant end) {
        Instant lock = weekClock.lockOf(week.getAreaId(), week.getWeek());
        return lock.plus(
                Duration.between(lock, end).dividedBy(retries(week) + 1L).multipliedBy(attempts));
    }
}
