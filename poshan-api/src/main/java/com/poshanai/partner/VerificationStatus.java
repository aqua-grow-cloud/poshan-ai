package com.poshanai.partner;

import java.util.Map;
import java.util.Set;

public enum VerificationStatus {
    DRAFT,
    SUBMITTED,
    MORE_NEEDED,
    APPROVED,
    REJECTED,
    SUSPENDED;

    private static final Map<VerificationStatus, Set<VerificationStatus>> NEXT = Map.of(
            DRAFT, Set.of(SUBMITTED),
            MORE_NEEDED, Set.of(SUBMITTED),
            SUBMITTED, Set.of(APPROVED, MORE_NEEDED, REJECTED),
            APPROVED, Set.of(SUSPENDED),
            SUSPENDED, Set.of(APPROVED),
            REJECTED, Set.of());

    public boolean canMoveTo(VerificationStatus target) {
        return NEXT.get(this).contains(target);
    }
}
