package com.poshanai.catalogue;

import java.util.UUID;

/** One row of a recipe list. */
public record RecipeSummaryView(
        UUID id, String key, String name, String cuisine, ReviewStatus status, int servings, int totalMinutes) {}
