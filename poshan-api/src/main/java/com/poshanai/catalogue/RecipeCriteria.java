package com.poshanai.catalogue;

import java.util.Set;
import java.util.UUID;

/**
 * What a recipe must satisfy to be suggested to someone. Every part is optional (null or empty means no limit).
 *
 * @param diet recipes must carry this diet tag (a vegan recipe carries both)
 * @param cuisines recipes must belong to one of these (ignoring case)
 * @param maxMinutes preparation plus cooking time at most this long
 * @param excludedIngredientIds recipes using any of these ingredients are left out
 */
public record RecipeCriteria(DietTag diet, Set<String> cuisines, Integer maxMinutes, Set<UUID> excludedIngredientIds) {

    public static RecipeCriteria anything() {
        return new RecipeCriteria(null, Set.of(), null, Set.of());
    }
}
