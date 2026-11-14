package com.poshanai.mealplanning;

import com.poshanai.catalogue.RecipeCardView;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One slot of a day.
 *
 * @param recipe the recipe, or null when it is no longer published (then {@code available} is false)
 */
public record PlanEntryView(
        MealSlot slot,
        boolean available,
        @Schema(nullable = true) RecipeCardView recipe) {}
