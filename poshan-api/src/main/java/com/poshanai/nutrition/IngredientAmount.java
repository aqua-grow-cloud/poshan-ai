package com.poshanai.nutrition;

import java.math.BigDecimal;

/**
 * How much of an ingredient goes into a recipe.
 *
 * @param estimated the grams are a best guess for an informal measure ("a handful")
 */
public record IngredientAmount(BigDecimal quantityG, boolean estimated, Per100g per100g) {}
