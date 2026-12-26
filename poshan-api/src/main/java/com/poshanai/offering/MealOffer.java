package com.poshanai.offering;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import com.poshanai.nutrition.Nutrient;
import com.poshanai.nutrition.Nutrients;
import com.poshanai.partner.NutritionistView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A meal as it stands on a given day, with everything that follows from its recipe.
 *
 * @param problems why it cannot be sold that day; empty when it can
 * @param recipeVersionId null when nothing is published
 */
public record MealOffer(
        UUID mealId,
        UUID recipeId,
        @Schema(nullable = true) UUID recipeVersionId,
        String market,
        String name,
        String description,
        MealCategory category,
        String cuisine,
        int portionG,
        String packaging,
        int useByDays,
        int priceCents,
        BigDecimal taxPercent,
        boolean active,
        Set<UUID> kitchenIds,
        int prepMinutes,
        int cookMinutes,
        @Schema(nullable = true) Nutrients nutrition,
        List<Nutrient> missingNutrients,
        Set<String> nutritionSources,
        Set<Allergen> allergens,
        Set<DietTag> diets,
        Set<UUID> ingredientIds,
        List<String> ingredients,
        @Schema(nullable = true) String sourceAuthor,
        NutritionistView nutritionist,
        List<String> problems) {

    public boolean sellable() {
        return problems.isEmpty();
    }

    /** Whether a customer with these wishes can be given this meal (BR-14). */
    public boolean suits(DietTag diet, Set<UUID> excludedIngredientIds) {
        return (diet == null || diets.contains(diet)) && Collections.disjoint(ingredientIds, excludedIngredientIds);
    }
}
