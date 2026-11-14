package com.poshanai.mealplanning.internal;

import com.poshanai.platform.InvalidInputException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Which weeks exist and which may still be changed. A week runs Monday to Sunday and "today" is the date in
 * Germany, where the pilot lives. The current week and the next {@value #WEEKS_AHEAD} weeks can be planned; a week
 * that is over can still be looked at.
 */
@Component
@RequiredArgsConstructor
public class PlanCalendar {

    private static final ZoneId PLANNING_ZONE = ZoneId.of("Europe/Berlin");
    private static final int WEEKS_AHEAD = 12;

    private final Clock clock;

    public LocalDate today() {
        return LocalDate.now(clock.withZone(PLANNING_ZONE));
    }

    /** The moment today began in Germany: the daily AI allowance counts from here. */
    public java.time.Instant startOfToday() {
        return today().atStartOfDay(PLANNING_ZONE).toInstant();
    }

    public LocalDate currentWeekStart() {
        return mondayOf(today());
    }

    public static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public boolean isEditable(LocalDate weekStart) {
        LocalDate current = currentWeekStart();
        return !weekStart.isBefore(current) && !weekStart.isAfter(current.plusWeeks(WEEKS_AHEAD));
    }

    public void requireEditable(LocalDate weekStart) {
        if (!isEditable(weekStart)) {
            throw new InvalidInputException(
                    weekStart.isBefore(currentWeekStart())
                            ? "That week is over and can no longer be changed."
                            : "That week is too far ahead to plan.");
        }
    }
}
