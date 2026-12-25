package com.poshanai.ordering;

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
    CUSTOMER_ABSENT
}
