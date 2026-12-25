package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/**
 * @param problem what the customer has to solve first by a swap, by leaving it out or by another window; null when fine
 * @param swaps meals this one can be swapped for
 */
public record CheckoutCell(
        LocalDate date,
        MealCategory category,
        @Schema(nullable = true) DeliveryWindow window,
        @Schema(nullable = true) MealOffer meal,
        boolean leftOut,
        @Schema(nullable = true) MealReason problem,
        List<MealOffer> swaps) {}
