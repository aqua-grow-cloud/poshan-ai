package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** @param payment the open payment, if there is one */
public record SubscriptionView(
        UUID id,
        String contractNo,
        String market,
        UUID planId,
        String planName,
        SubscriptionStatus status,
        Set<MealCategory> categories,
        Set<DayOfWeek> days,
        Set<DeliveryWindow> windows,
        int portions,
        LocalDate startWeek,
        @Schema(nullable = true) LocalDate endWeek,
        @Schema(nullable = true) LocalDate pauseFrom,
        @Schema(nullable = true) LocalDate pauseUntil,
        @Schema(nullable = true) LocalDate nextChargedWeek,
        @Schema(nullable = true) Instant nextChargeAt,
        @Schema(nullable = true) PaymentView payment) {}
