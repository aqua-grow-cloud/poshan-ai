package com.poshanai.offering;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.util.UUID;

/** @param option 0 for the meal of the cell, 1 and 2 for what it may be swapped for */
public record PlanSlotInput(
        @Min(1) @Max(4) int week,
        @NotNull DayOfWeek weekday,
        @NotNull MealCategory category,
        @Min(0) @Max(2) int option,
        @NotNull UUID mealId) {}
