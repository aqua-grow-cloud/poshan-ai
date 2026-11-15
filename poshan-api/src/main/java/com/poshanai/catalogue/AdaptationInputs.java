package com.poshanai.catalogue;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * What is needed to ask for changes to one recipe: the ingredients that conflict with the person (and how much of
 * each) and the published ingredients that may replace them. Names only; nothing about the person.
 */
public record AdaptationInputs(
        UUID recipeId,
        String recipeName,
        List<ConflictingLine> conflicting,
        List<IngredientOptionView> allowedReplacements) {

    public record ConflictingLine(UUID ingredientId, String name, BigDecimal grams) {}
}
