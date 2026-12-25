package com.poshanai.ordering;

public enum SubscriptionStatus {
    PENDING_PAYMENT,
    ACTIVE,
    PAUSED,
    PAST_DUE,
    CANCELLING,
    ENDED;

    /** Whether new weeks are planned and charged. */
    public boolean isRunning() {
        return this == ACTIVE || this == PAUSED || this == CANCELLING;
    }
}
