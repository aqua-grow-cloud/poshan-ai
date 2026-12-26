package com.poshanai.settings;

import com.poshanai.platform.BusinessRuleViolationException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

/** The steps of the weekly clock, which only work in this order. */
final class WeeklySteps {

    static final List<BusinessParameter> ORDER = List.of(
            BusinessParameter.WEEKLY_LOCK,
            BusinessParameter.PAYMENT_RETRY_END,
            BusinessParameter.KITCHEN_RESPONSE,
            BusinessParameter.SECOND_ROUND_END,
            BusinessParameter.FINAL_DECISION);

    /** After the notice, for sending it and for collecting the money. */
    private static final Duration TIME_TO_PAY = Duration.ofHours(1);

    private WeeklySteps() {}

    /** @param paymentNotice how long before an automatic payment customers there have to be told */
    static void require(Function<BusinessParameter, String> valueOf, String country, Duration paymentNotice) {
        WeekMoment earlier = null;
        for (BusinessParameter step : ORDER) {
            WeekMoment moment = WeekMoment.parse(valueOf.apply(step));
            if (earlier != null && moment.compareTo(earlier) <= 0) {
                throw new BusinessRuleViolationException(
                        "The weekly steps would no longer follow each other: " + step + " has to come later.");
            }
            if (step == BusinessParameter.PAYMENT_RETRY_END && !paymentNotice.isZero()) {
                Duration needed = paymentNotice.plus(TIME_TO_PAY);
                LocalDate anyMonday = LocalDate.EPOCH.minusDays(3);
                if (Duration.between(earlier.inWeekOf(anyMonday), moment.inWeekOf(anyMonday))
                                .compareTo(needed)
                        < 0) {
                    throw new BusinessRuleViolationException("In " + country + " customers are told "
                            + paymentNotice.toHours() + " hours before a payment, so PAYMENT_RETRY_END has to come at"
                            + " least " + needed.toHours() + " hours after WEEKLY_LOCK.");
                }
            }
            earlier = moment;
        }
    }
}
