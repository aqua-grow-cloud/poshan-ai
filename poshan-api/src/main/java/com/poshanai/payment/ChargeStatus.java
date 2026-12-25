package com.poshanai.payment;

public enum ChargeStatus {
    NEW,
    /** The provider was asked and we do not know the answer yet. */
    IN_PROGRESS,
    ACTION_REQUIRED,
    DECLINED,
    /** Being given up; a payment that went through after all still counts. */
    CLOSING,
    SUCCEEDED,
    CLOSED;

    public boolean isFinal() {
        return this == SUCCEEDED || this == CLOSED;
    }
}
