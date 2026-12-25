package com.poshanai.fulfilment;

/** One box on its way. Who takes it, and whether anybody does, is a matter of its run. */
public enum DeliveryStatus {
    WAITING,
    COLLECTED,
    EN_ROUTE,
    DELIVERED,
    FAILED,
    CANCELLED;

    public boolean isFinal() {
        return this == DELIVERED || this == FAILED || this == CANCELLED;
    }
}
