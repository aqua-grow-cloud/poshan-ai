package com.poshanai.fulfilment;

import com.poshanai.ordering.MealStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** @param conflict why this customer must not get the suggested replacement; null when they can */
public record CaseMealView(
        UUID customerMealId,
        String customer,
        String name,
        LocalDate serviceDate,
        MealStatus status,
        boolean settled,
        @Schema(nullable = true) String conflict) {}
