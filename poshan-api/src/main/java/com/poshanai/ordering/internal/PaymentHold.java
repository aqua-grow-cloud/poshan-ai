package com.poshanai.ordering.internal;

import com.poshanai.ordering.WeekStatus;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Keeps a week from being charged before the time we have told the customer. */
@Component
@RequiredArgsConstructor
public class PaymentHold {

    private final WeekClock weekClock;
    private final Clock clock;

    /** Whether the week is fixed and still has to wait for its payment. */
    public boolean holds(ServiceWeek week) {
        return week.getStatus() == WeekStatus.LOCKED
                && !weekClock.paymentNotice(week.getAreaId()).isZero()
                && (week.getChargeFrom() == null || clock.instant().isBefore(week.getChargeFrom()));
    }
}
