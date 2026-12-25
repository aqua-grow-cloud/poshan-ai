package com.poshanai.offering;

import jakarta.validation.constraints.NotNull;

/** What a reviewer has to look at. Approval needs every answer to be yes. */
public record ReviewChecklist(
        @NotNull Boolean rights,
        @NotNull Boolean allergens,
        @NotNull Boolean nutrition,
        @NotNull Boolean foodSafety,
        @NotNull Boolean claims) {

    boolean allPassed() {
        return rights && allergens && nutrition && foodSafety && claims;
    }
}
