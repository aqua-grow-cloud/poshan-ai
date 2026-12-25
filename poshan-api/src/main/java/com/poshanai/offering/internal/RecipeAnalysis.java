package com.poshanai.offering.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import com.poshanai.nutrition.NutritionResult;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What follows from a recipe's ingredients, worked out each time and never typed in.
 *
 * @param withoutGrams ingredients whose unit nobody has converted to grams yet
 * @param unpublished ingredients that are not (or no longer) reviewed, so neither are their allergens
 */
public record RecipeAnalysis(
        NutritionResult perServing,
        Set<Allergen> allergens,
        Set<DietTag> diets,
        Set<UUID> ingredientIds,
        List<String> ingredientNames,
        Set<String> dataSources,
        List<String> withoutGrams,
        List<String> unpublished,
        Map<UUID, String> notVegan,
        Map<UUID, String> notVegetarian,
        Instant ingredientsChangedAt) {

    /** The ingredients that do not fit a diet, by name. */
    public Collection<String> against(DietTag diet) {
        return diet == null ? List.of() : (diet == DietTag.VEGAN ? notVegan : notVegetarian).values();
    }
}
