package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** A meal that is paid for and has to be cooked. Says who it is for only by an id. */
public record ConfirmedMeal(
        UUID id,
        UUID userId,
        LocalDate week,
        LocalDate serviceDate,
        MealCategory category,
        DeliveryWindow window,
        UUID mealId,
        UUID recipeId,
        UUID recipeVersionId,
        String name,
        MealStatus status,
        @Schema(nullable = true) UUID kitchenId) {}
