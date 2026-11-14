package com.poshanai.mealplanning;

import com.poshanai.nutrition.NutritionResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/**
 * One day of a plan.
 *
 * @param nutrition what one serving of each planned recipe comes to; null when the day is empty or a recipe is
 *     no longer available. A nutrient that cannot be calculated inside it is missing, never zero.
 */
public record PlanDayView(
        LocalDate date,
        List<PlanEntryView> entries,
        @Schema(nullable = true) NutritionResult nutrition) {}
