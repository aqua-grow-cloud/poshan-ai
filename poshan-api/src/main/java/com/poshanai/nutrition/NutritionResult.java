package com.poshanai.nutrition;

import java.util.List;

/**
 * Totals for a whole recipe and for one serving.
 *
 * @param missing nutrients that could not be computed because some ingredient lacks that value
 * @param approximate at least one amount is an estimate, so every figure is approximate
 */
public record NutritionResult(Nutrients total, Nutrients perServing, List<Nutrient> missing, boolean approximate) {}
