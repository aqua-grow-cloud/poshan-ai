package com.poshanai.catalogue;

import java.util.List;
import java.util.UUID;

/** A recipe as the operator reviews it, with what needs attention before publishing. */
public record RecipeDetailView(
        UUID id,
        String key,
        String name,
        String description,
        String cuisine,
        int prepMinutes,
        int cookMinutes,
        Difficulty difficulty,
        int servings,
        ReviewStatus status,
        String sourceVideoRef,
        List<DietTag> dietTags,
        List<RecipeLineView> ingredients,
        List<String> steps,
        List<String> warnings) {}
