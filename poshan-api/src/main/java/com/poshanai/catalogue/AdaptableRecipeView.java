package com.poshanai.catalogue;

import java.util.List;

/** A published recipe that a person cannot use as it is, and the ingredients in it that do not fit them. */
public record AdaptableRecipeView(RecipeCardView recipe, List<String> conflictingIngredients) {}
