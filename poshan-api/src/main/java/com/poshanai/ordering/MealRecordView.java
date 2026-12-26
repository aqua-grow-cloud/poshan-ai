package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** One meal behind the daily figures. Does not say whose it is: nobody needs that to understand a number. */
public record MealRecordView(
        UUID id,
        String name,
        MealCategory category,
        @Schema(nullable = true) DeliveryWindow window,
        @Schema(nullable = true) UUID kitchenId,
        @Schema(nullable = true) String kitchen,
        MealStatus status,
        @Schema(nullable = true) MealReason reason) {}
