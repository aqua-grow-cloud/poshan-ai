package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.util.UUID;

/** The customer's decision about one cell of the first week. @param mealId null to leave the cell out */
public record CellChoice(
        @NotNull DayOfWeek weekday,
        @NotNull MealCategory category,
        @Schema(nullable = true) UUID mealId) {}
