package com.poshanai.settings;

/** What a parameter's text value has to look like. */
enum ParameterKind {
    NUMBER,
    /** Money in hundredths of a currency, so it never counts for more than one market. */
    AMOUNT,
    /** A moment in the week, for example {@code THURSDAY 12:00}. */
    WEEK_MOMENT,
    TIME,
    /** For example {@code 17:00-21:00}. */
    TIME_RANGE
}
