package com.poshanai.customer;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientOptionView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * @param diet null for no restriction
 * @param saved whether the customer has answered at all; somebody without wishes has saved an empty profile
 */
public record DietaryProfile(
        @Schema(nullable = true) DietTag diet,
        List<IngredientOptionView> excludedIngredients,
        Set<String> cuisines,
        Set<NutritionGoal> goals,
        boolean noAllergyConfirmed,
        boolean saved) {

    public Set<UUID> excludedIds() {
        return excludedIngredients.stream().map(IngredientOptionView::id).collect(Collectors.toSet());
    }
}
