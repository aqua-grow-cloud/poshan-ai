package com.poshanai.offering;

import com.poshanai.partner.NutritionistView;
import java.util.List;
import java.util.UUID;

/**
 * A published recipe that may be sold and is not a meal in every market yet.
 *
 * @param markets where it is no meal yet
 */
public record SellableRecipeView(
        UUID recipeId,
        String name,
        MealCategory category,
        int servingSizeG,
        List<String> markets,
        NutritionistView nutritionist) {}
