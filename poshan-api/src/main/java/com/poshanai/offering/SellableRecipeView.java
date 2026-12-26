package com.poshanai.offering;

import com.poshanai.partner.NutritionistView;
import java.util.UUID;

/** A published recipe that may be sold and is no meal yet. */
public record SellableRecipeView(
        UUID recipeId, String name, MealCategory category, int servingSizeG, NutritionistView nutritionist) {}
