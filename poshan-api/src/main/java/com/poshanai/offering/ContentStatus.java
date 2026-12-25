package com.poshanai.offering;

import java.util.Map;
import java.util.Set;

public enum ContentStatus {
    DRAFT,
    SUBMITTED,
    CHANGES_REQUESTED,
    APPROVED,
    PUBLISHED,
    SUPERSEDED,
    WITHDRAWN;

    private static final Map<ContentStatus, Set<ContentStatus>> NEXT = Map.of(
            DRAFT, Set.of(SUBMITTED),
            CHANGES_REQUESTED, Set.of(SUBMITTED),
            SUBMITTED, Set.of(DRAFT, CHANGES_REQUESTED, APPROVED),
            APPROVED, Set.of(PUBLISHED, DRAFT),
            PUBLISHED, Set.of(SUPERSEDED, WITHDRAWN),
            SUPERSEDED, Set.of(WITHDRAWN),
            WITHDRAWN, Set.of());

    public boolean canMoveTo(ContentStatus target) {
        return NEXT.get(this).contains(target);
    }

    /** Only these can be edited; anything later is fixed for good. */
    public boolean isEditable() {
        return this == DRAFT || this == CHANGES_REQUESTED;
    }

    /** Whether it was released once and not taken back: such a version may still be used by weeks it was planned for. */
    public boolean isReleased() {
        return this == PUBLISHED || this == SUPERSEDED;
    }
}
