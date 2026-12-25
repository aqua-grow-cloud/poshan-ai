package com.poshanai.fulfilment;

import java.util.EnumSet;
import java.util.Set;

public enum RunStatus {
    /** Grouped by the system; an operator has to confirm it. */
    SUGGESTED,
    /** Being offered to delivery partners. */
    SEARCHING,
    ACCEPTED,
    COLLECTED,
    EN_ROUTE,
    FINISHED,
    CANCELLED;

    /** A driver is responsible for it. */
    public static final Set<RunStatus> WITH_DRIVER = EnumSet.of(ACCEPTED, COLLECTED, EN_ROUTE);

    public static final Set<RunStatus> WITHOUT_DRIVER = EnumSet.of(SUGGESTED, SEARCHING);

    public static final Set<RunStatus> OPEN = EnumSet.of(SUGGESTED, SEARCHING, ACCEPTED, COLLECTED, EN_ROUTE);
}
