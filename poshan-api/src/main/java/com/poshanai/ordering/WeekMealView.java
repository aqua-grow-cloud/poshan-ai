package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One promised portion as the customer sees it.
 *
 * @param kitchen null while nobody has accepted: the screen says "to be assigned"
 * @param driver the first name, only while the food is on its way; so are the next two
 * @param handoverCode the customer tells it to the driver at the door
 * @param changed the kitchen or the delivery partner is another one than was shown before
 */
public record WeekMealView(
        UUID id,
        LocalDate date,
        MealCategory category,
        int portionNo,
        MealStatus status,
        @Schema(nullable = true) MealReason reason,
        String name,
        int priceCents,
        @Schema(nullable = true) DeliveryWindow window,
        @Schema(nullable = true) Instant expectedFrom,
        @Schema(nullable = true) Instant expectedUntil,
        @Schema(nullable = true) Instant deliveredAt,
        @Schema(nullable = true) String kitchen,
        @Schema(nullable = true) String courier,
        @Schema(nullable = true) String driver,
        @Schema(nullable = true) Instant expectedAt,
        @Schema(nullable = true) String handoverCode,
        boolean changed,
        @Schema(nullable = true) MealOffer details) {}
