package com.poshanai.catalogue;

import com.poshanai.nutrition.NutritionResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * What an adaptation would do, before anything is saved: each change in plain words, and what one serving comes to
 * before and after (computed by the nutrition engine from the ingredients, never by the AI).
 */
public record AdaptationPreview(
        UUID recipeId,
        String recipeName,
        List<Change> changes,
        NutritionResult before,
        NutritionResult after,
        List<DietTag> dietTagsAfter) {

    /** One ingredient taken out, and what replaces it (null: left out). */
    public record Change(
            UUID ingredientId,
            String ingredientName,
            @Schema(nullable = true) UUID replacementIngredientId,
            @Schema(nullable = true) String replacementName) {}
}
