package com.poshanai.ordering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * @param totalCents what the week costs as it stands now; fixed once it is locked or paid
 * @param chargeAt when a fixed week is charged, as we have told the customer; null when nothing is announced
 */
public record WeekView(
        LocalDate week,
        String market,
        WeekStatus status,
        boolean paid,
        boolean changeable,
        Instant lockAt,
        @Schema(nullable = true) Instant chargeAt,
        int deliveryFeeCents,
        int totalCents,
        List<WeekMealView> meals) {}
