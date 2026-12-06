package com.poshanai.catalogue;

import com.poshanai.nutrition.NutritionResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * A published recipe as a family sees it. Allergens are informational only: Poshan AI makes no
 * allergy-safety promise.
 */
public record PublishedRecipeView(
        UUID id,
        String name,
        String description,
        String cuisine,
        int prepMinutes,
        int cookMinutes,
        Difficulty difficulty,
        int servings,
        List<DietTag> dietTags,
        List<UUID> attributeOptionIds,
        List<PublishedRecipeLineView> ingredients,
        List<String> steps,
        List<Allergen> allergens,
        NutritionResult nutrition,
        @Schema(nullable = true) String adaptedFrom) {}
