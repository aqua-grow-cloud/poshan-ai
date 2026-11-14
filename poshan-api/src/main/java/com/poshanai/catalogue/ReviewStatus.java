package com.poshanai.catalogue;

/** Where an ingredient or recipe is on its way to families: DRAFT, then REVIEWED, then PUBLISHED. */
public enum ReviewStatus {
    DRAFT,
    REVIEWED,
    PUBLISHED;

    /** Forward one step at a time; back to DRAFT from either later state. Nothing else. */
    public boolean canMoveTo(ReviewStatus target) {
        return switch (this) {
            case DRAFT -> target == REVIEWED;
            case REVIEWED -> target == PUBLISHED || target == DRAFT;
            case PUBLISHED -> target == DRAFT;
        };
    }
}
