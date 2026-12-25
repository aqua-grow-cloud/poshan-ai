package com.poshanai.ordering;

public enum WeekStatus {
    /** The customer can still change it. */
    OPEN,
    /** Fixed, but the money has not arrived yet. */
    LOCKED,
    PAID,
    UNPAID,
    CANCELLED
}
