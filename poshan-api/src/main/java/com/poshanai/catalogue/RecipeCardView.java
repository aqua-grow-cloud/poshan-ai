package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A published recipe as a family sees it in a list.
 *
 * @param kcalPerServing null when the energy cannot be calculated because some ingredient lacks a protein, carbohydrate or fat value
 * @param approximate some amount in the recipe is an estimate
 * @param adaptedFrom for a person's own adapted recipe, the catalogue recipe it was made from; otherwise null
 */
public record RecipeCardView(
        UUID id,
        String name,
        RecipeKind kind,
        String cuisine,
        Difficulty difficulty,
        int totalMinutes,
        int servings,
        List<DietTag> dietTags,
        @Schema(nullable = true) BigDecimal kcalPerServing,
        boolean approximate,
        @Schema(nullable = true) String adaptedFrom) {}
