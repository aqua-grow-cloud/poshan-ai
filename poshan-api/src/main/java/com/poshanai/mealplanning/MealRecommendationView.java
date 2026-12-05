package com.poshanai.mealplanning;

import java.time.LocalDate;
import java.util.List;

/**
 * What a person could eat in one slot of one day.
 *
 * @param slotFilled the person has already planned something in this slot
 * @param picks at most a handful of recipes that fit their food preferences, best first; empty when none fit
 */
public record MealRecommendationView(
        LocalDate date, MealSlot slot, boolean slotFilled, List<RecommendedMealView> picks) {}
