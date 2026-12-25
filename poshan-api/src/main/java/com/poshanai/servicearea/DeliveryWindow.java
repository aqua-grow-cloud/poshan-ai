package com.poshanai.servicearea;

import com.poshanai.settings.BusinessParameter;
import java.time.LocalDate;

/** The three fixed delivery windows. The hours are parameters; the first one is on the day before the meals. */
public enum DeliveryWindow {
    EVENING_BEFORE(BusinessParameter.WINDOW_EVENING_BEFORE, 1),
    MORNING(BusinessParameter.WINDOW_MORNING, 0),
    MIDDAY(BusinessParameter.WINDOW_MIDDAY, 0);

    private final BusinessParameter hours;
    private final int daysBefore;

    DeliveryWindow(BusinessParameter hours, int daysBefore) {
        this.hours = hours;
        this.daysBefore = daysBefore;
    }

    BusinessParameter hours() {
        return hours;
    }

    /** The calendar day on which this window for the given service day falls. */
    public LocalDate dayFor(LocalDate serviceDay) {
        return serviceDay.minusDays(daysBefore);
    }
}
