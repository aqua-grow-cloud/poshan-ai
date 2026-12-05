package com.poshanai.mealplanning.internal;

import com.poshanai.mealplanning.MealSlot;
import com.poshanai.platform.InvalidInputException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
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

    /** The slots of a day in the order they are eaten. */
    public static final List<MealSlot> DAY_ORDER =
            List.of(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.SNACK, MealSlot.DINNER);

    private static final LocalTime BREAKFAST_UNTIL = LocalTime.of(10, 30);
    private static final LocalTime LUNCH_UNTIL = LocalTime.of(15, 0);
    private static final LocalTime SNACK_UNTIL = LocalTime.of(17, 0);
    private static final LocalTime DINNER_UNTIL = LocalTime.of(21, 0);

    private final Clock clock;

    public LocalDate today() {
        return LocalDate.now(clock.withZone(PLANNING_ZONE));
    }

    /** The moment today began in Germany: the daily AI allowance counts from here. */
    public java.time.Instant startOfToday() {
        return today().atStartOfDay(PLANNING_ZONE).toInstant();
    }

    /** The meal that comes next in Germany right now: tomorrow's breakfast late in the evening. */
    public MealMoment nextMeal() {
        var now = java.time.ZonedDateTime.now(clock.withZone(PLANNING_ZONE));
        return mealAt(now.toLocalDate(), now.toLocalTime());
    }

    /** The slot that is next at a time of day; after the last dinner time it is the next day's breakfast. */
    public static MealMoment mealAt(LocalDate date, LocalTime time) {
        if (time.isBefore(BREAKFAST_UNTIL)) {
            return new MealMoment(date, MealSlot.BREAKFAST);
        }
        if (time.isBefore(LUNCH_UNTIL)) {
            return new MealMoment(date, MealSlot.LUNCH);
        }
        if (time.isBefore(SNACK_UNTIL)) {
            return new MealMoment(date, MealSlot.SNACK);
        }
        if (time.isBefore(DINNER_UNTIL)) {
            return new MealMoment(date, MealSlot.DINNER);
        }
        return new MealMoment(date.plusDays(1), MealSlot.BREAKFAST);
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
