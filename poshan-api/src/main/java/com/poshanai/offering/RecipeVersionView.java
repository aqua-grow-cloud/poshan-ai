package com.poshanai.offering;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import com.poshanai.nutrition.Nutrient;
import com.poshanai.nutrition.Nutrients;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A version as its author and the reviewer see it. */
public record RecipeVersionView(
        UUID id,
        UUID recipeId,
        UUID organisationId,
        int versionNo,
        long editVersion,
        ContentStatus status,
        @Schema(nullable = true) String reason,
        RecipeInput content,
        boolean licenceFilePresent,
        Nutrients nutritionPerServing,
        List<Nutrient> missingNutrients,
        Set<String> nutritionSources,
        Set<Allergen> allergens,
        Set<DietTag> diets,
        List<String> problems,
        List<String> claims) {}
