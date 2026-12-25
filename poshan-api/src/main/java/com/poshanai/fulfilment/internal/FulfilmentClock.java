package com.poshanai.fulfilment.internal;

import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.servicearea.DeliveryWindow;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The deadlines of cooking and delivering, from the weekly clock and the delivery windows. */
@Component
@RequiredArgsConstructor
public class FulfilmentClock {

    private final WeekClock weekClock;
    private final SettingsService settingsService;
    private final Clock clock;

    /** Food is cooked, chilled and packed on the day before it is eaten. */
    public static LocalDate productionDate(LocalDate serviceDate) {
        return serviceDate.minusDays(1);
    }

    /** When boxes of a window have to be ready. */
    public Instant pickupAt(UUID areaId, DeliveryWindow window, LocalDate serviceDate) {
        int minutes = settingsService.number(BusinessParameter.PICKUP_LEAD_MINUTES, areaId, serviceDate);
        return weekClock.windowTimes(areaId, window, serviceDate).from().minus(Duration.ofMinutes(minutes));
    }

    /** From this moment on nobody can pay for the week any more, so the number of meals is final. */
    public boolean demandIsFinal(UUID areaId, LocalDate week) {
        return !clock.instant().isBefore(weekClock.deadline(BusinessParameter.PAYMENT_RETRY_END, areaId, week));
    }

    /**
     * How long a kitchen may still be looked for. A meal that has had a kitchen before can be saved until it would
     * have to be picked up; one that never had one is given up on the last decision day.
     */
    public Instant giveUpAt(UUID areaId, ConfirmedMeal meal) {
        return meal.kitchenId() == null
                ? weekClock.deadline(BusinessParameter.FINAL_DECISION, areaId, meal.week())
                : pickupAt(areaId, meal.window(), meal.serviceDate());
    }

    /** The first round has until the common deadline; everything asked later has a few hours. */
    public Instant respondBy(UUID areaId, LocalDate week, Instant giveUpAt) {
        Instant now = clock.instant();
        Instant common = weekClock.deadline(BusinessParameter.KITCHEN_RESPONSE, areaId, week);
        Instant wanted = now.isBefore(common)
                ? common
                : now.plus(Duration.ofHours(settingsService.number(
                        BusinessParameter.KITCHEN_REASSIGNMENT_HOURS, areaId, weekClock.today(areaId))));
        return wanted.isBefore(giveUpAt) ? wanted : giveUpAt;
    }
}
