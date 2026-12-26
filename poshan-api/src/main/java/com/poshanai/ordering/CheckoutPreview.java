package com.poshanai.ordering;

import com.poshanai.payment.TaxPart;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything the customer has to know before paying.
 *
 * @param blockers reasons why nothing can be ordered at all, in words
 * @param termsToAccept the version of the terms the customer has to accept with this order; null if they already have
 * @param cancelBy until when the week after the first can still be cancelled; it renews every week
 */
public record CheckoutPreview(
        String planName,
        LocalDate startWeek,
        List<CheckoutCell> cells,
        int mealsCents,
        int deliveries,
        int deliveryFeeCents,
        int totalCents,
        List<TaxPart> taxes,
        boolean renewsWeekly,
        Instant cancelBy,
        List<String> blockers,
        @Schema(nullable = true) String termsToAccept,
        boolean payable) {}
