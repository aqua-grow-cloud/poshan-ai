package com.poshanai.catalogue;

import com.poshanai.nutrition.NutritionResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** A recipe as the operator reviews it, with what needs attention before publishing. */
public record RecipeDetailView(
        UUID id,
        String key,
        RecipeKind kind,
        String name,
        String description,
        String cuisine,
        int prepMinutes,
        int cookMinutes,
        Difficulty difficulty,
        int servings,
        ReviewStatus status,
        @Schema(nullable = true) String sourceVideoRef,
        List<DietTag> dietTags,
        List<UUID> categoryIds,
        List<UUID> attributeOptionIds,
        List<RecipeLineView> ingredients,
        List<String> steps,
        NutritionResult nutrition,
        List<String> warnings) {}
