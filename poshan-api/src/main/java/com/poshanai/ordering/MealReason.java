package com.poshanai.ordering;

import java.util.Locale;

/** Why a meal is not (or was not) served. */
public enum MealReason {
    CUSTOMER,
    WISHES,
    NOT_AVAILABLE,
    NO_WINDOW,
    NO_ADDRESS,
    NOT_PAID,
    ENDED,
    SAFETY,
    NO_KITCHEN,
    KITCHEN_FAILED,
    NO_COURIER,
    DELIVERY_FAILED,
    CUSTOMER_ABSENT;

    /** For partners and staff. */
    public String words() {
        return name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
