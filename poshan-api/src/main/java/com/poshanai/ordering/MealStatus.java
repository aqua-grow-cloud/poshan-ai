package com.poshanai.ordering;

import java.util.Map;
import java.util.Set;

/** The state of one promised meal, as in section 8 of the requirements. */
public enum MealStatus {
    SCHEDULED,
    SKIPPED,
    ASSIGNED,
    ACCEPTED,
    IN_PREPARATION,
    PACKED,
    OUT_FOR_DELIVERY,
    DELIVERED,
    FAILED,
    CANCELLED;

    private static final Map<MealStatus, Set<MealStatus>> NEXT = Map.of(
            SCHEDULED, Set.of(SKIPPED, ASSIGNED, CANCELLED),
            SKIPPED, Set.of(SCHEDULED),
            ASSIGNED, Set.of(SCHEDULED, ACCEPTED, CANCELLED),
            ACCEPTED, Set.of(SCHEDULED, IN_PREPARATION, CANCELLED),
            // Food on its way is only stopped for safety; anything else that goes wrong there is a failure.
            IN_PREPARATION, Set.of(PACKED, FAILED, CANCELLED),
            PACKED, Set.of(OUT_FOR_DELIVERY, FAILED, CANCELLED),
            OUT_FOR_DELIVERY, Set.of(DELIVERED, FAILED, CANCELLED),
            DELIVERED, Set.of(),
            FAILED, Set.of(),
            CANCELLED, Set.of());

    public boolean canMoveTo(MealStatus target) {
        return NEXT.get(this).contains(target);
    }

    public boolean isFinal() {
        return NEXT.get(this).isEmpty();
    }

    /** Whether it counts as ordered: it has a price and somebody cooks it. */
    public boolean isOrdered() {
        return this != SKIPPED && this != CANCELLED && this != FAILED;
    }
}
