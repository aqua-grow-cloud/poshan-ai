package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A published recipe as a family sees it in a list.
 *
 * @param kcalPerServing null when the energy cannot be computed because some ingredient lacks the value
 * @param approximate some amount in the recipe is an estimate
 */
public record RecipeCardView(
        UUID id,
        String name,
        String cuisine,
        Difficulty difficulty,
        int totalMinutes,
        int servings,
        List<DietTag> dietTags,
        @Schema(nullable = true) BigDecimal kcalPerServing,
        boolean approximate) {}
