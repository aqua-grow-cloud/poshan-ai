package com.poshanai.catalogue;

import java.util.Set;
import java.util.UUID;

/**
 * What a family may narrow the recipe list by. Every part is optional.
 *
 * @param text part of the name
 * @param cuisine exact cuisine, ignoring case
 * @param maxMinutes preparation plus cooking time at most this long
 * @param categoryId a category: recipes in it or anywhere below it
 * @param attributeOptionIds attribute values: a recipe must have one of the chosen values of each attribute that has any
 */
public record RecipeFilter(
        String text, String cuisine, DietTag diet, Integer maxMinutes, UUID categoryId, Set<UUID> attributeOptionIds) {

    public RecipeFilter {
        attributeOptionIds = attributeOptionIds == null ? Set.of() : Set.copyOf(attributeOptionIds);
    }
}
