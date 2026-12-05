package com.poshanai.mealplanning;

import com.poshanai.catalogue.RecipeCardView;
import java.util.List;

/** One suggested recipe with the plain reasons it was suggested. The reasons are written by our code. */
public record RecommendedMealView(RecipeCardView recipe, List<String> reasons) {}
