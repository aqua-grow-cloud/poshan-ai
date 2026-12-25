package com.poshanai.fulfilment;

import java.util.EnumSet;
import java.util.Set;

public enum BatchStatus {
    /** Suggested by the system; the kitchen does not know about it yet. */
    PLANNED,
    PROPOSED,
    ACCEPTED,
    IN_PREPARATION,
    PREPARED,
    PACKED,
    HANDED_OVER,
    REJECTED,
    EXPIRED,
    CANCELLED,
    FAILED;

    /** Work that takes up capacity, whether promised or only asked for. */
    public static final Set<BatchStatus> TAKING_CAPACITY =
            EnumSet.of(PLANNED, PROPOSED, ACCEPTED, IN_PREPARATION, PREPARED, PACKED, HANDED_OVER);

    /** Work a kitchen has said yes to. */
    public static final Set<BatchStatus> PROMISED = EnumSet.of(ACCEPTED, IN_PREPARATION, PREPARED, PACKED, HANDED_OVER);

    /** Work a kitchen still has in its hands. */
    public static final Set<BatchStatus> IN_KITCHEN = EnumSet.of(ACCEPTED, IN_PREPARATION, PREPARED, PACKED);
}
