package com.poshanai.settings;

import com.poshanai.platform.InvalidInputException;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/** Everything the business can change without new code, with the default proposed in the PRD (P-01 to P-18). */
public enum BusinessParameter {
    WEEKLY_LOCK("THURSDAY 12:00"),
    PAYMENT_RETRY_END("THURSDAY 18:00"),
    KITCHEN_RESPONSE("FRIDAY 12:00"),
    SECOND_ROUND_END("FRIDAY 18:00"),
    FINAL_DECISION("SATURDAY 12:00"),
    PAYMENT_RETRIES("2", 0, 10),
    SCHEDULE_AHEAD_WEEKS("2", 1, 8),
    KITCHEN_REASSIGNMENT_HOURS("4", 1, 48),
    COURIER_RESPONSE_MINUTES("120", 5, 1440),
    WINDOW_EVENING_BEFORE(ParameterKind.TIME_RANGE, "17:00-21:00"),
    WINDOW_MORNING(ParameterKind.TIME_RANGE, "06:00-08:00"),
    WINDOW_MIDDAY(ParameterKind.TIME_RANGE, "11:00-13:00"),
    DOOR_WAIT_MINUTES("10", 1, 60),
    LONGEST_PAUSE_WEEKS("8", 1, 52),
    CAPACITY_BUFFER_PERCENT("10", 0, 90),
    ADDRESS_VISIBLE_HOURS("24", 0, 168),
    WASTE_PERCENT("5", 0, 100),
    PROBLEM_REPORT_HOURS("24", 1, 168),
    MEAL_TIME_BREAKFAST(ParameterKind.TIME, "08:00"),
    MEAL_TIME_MORNING_DRINK(ParameterKind.TIME, "10:00"),
    MEAL_TIME_LUNCH(ParameterKind.TIME, "13:00"),
    MEAL_TIME_AFTERNOON_SNACK(ParameterKind.TIME, "16:00"),
    MEAL_TIME_DINNER(ParameterKind.TIME, "19:00"),
    KITCHENS_TO_OPEN_AREA("2", 1, 100),
    COURIERS_PER_WINDOW_TO_OPEN_AREA("2", 1, 100),
    /** Nobody has decided a fee yet, so none is charged until one is approved. */
    DELIVERY_FEE_CENTS(ParameterKind.AMOUNT, "0", 0, 10_000),
    /** Boxes are ready this long before their delivery window starts. */
    PICKUP_LEAD_MINUTES("60", 15, 240),
    /** How long a stop takes on average, to see whether a run fits its window. */
    RUN_MINUTES_PER_STOP("10", 1, 60),
    MAX_BOXES_PER_RUN("20", 1, 200),
    /** A refund by staff above this needs a second person. */
    REFUND_SECOND_APPROVAL_CENTS(ParameterKind.AMOUNT, "5000", 0, 1_000_000);

    private final ParameterKind kind;
    private final String defaultValue;
    private final int min;
    private final int max;

    BusinessParameter(String weekMoment) {
        this(ParameterKind.WEEK_MOMENT, weekMoment);
    }

    BusinessParameter(ParameterKind kind, String defaultValue) {
        this.kind = kind;
        this.defaultValue = defaultValue;
        this.min = 0;
        this.max = 0;
    }

    BusinessParameter(String number, int min, int max) {
        this(ParameterKind.NUMBER, number, min, max);
    }

    BusinessParameter(ParameterKind kind, String number, int min, int max) {
        this.kind = kind;
        this.defaultValue = number;
        this.min = min;
        this.max = max;
    }

    public String defaultValue() {
        return defaultValue;
    }

    boolean isAmount() {
        return kind == ParameterKind.AMOUNT;
    }

    /**
     * Refuses a value of the wrong form or outside the allowed range.
     *
     * @param ownMax the highest value where the usual one does not fit; else null
     */
    void check(String value, Integer ownMax) {
        int highest = ownMax == null ? max : ownMax;
        try {
            switch (kind) {
                case NUMBER, AMOUNT -> {
                    int number = Integer.parseInt(value);
                    if (number < min || number > highest) {
                        throw new InvalidInputException(name() + " has to be between " + min + " and " + highest + ".");
                    }
                }
                case WEEK_MOMENT -> WeekMoment.parse(value);
                case TIME -> LocalTime.parse(value);
                case TIME_RANGE -> TimeRange.parse(value);
            }
        } catch (DateTimeParseException | IllegalArgumentException malformed) {
            throw new InvalidInputException(name() + " needs a value like " + defaultValue + ".");
        }
    }
}
