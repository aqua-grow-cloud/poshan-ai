package com.poshanai.ordering;

import com.poshanai.payment.TaxPart;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything the customer has to know before paying.
 *
 * @param blockers reasons why nothing can be ordered at all, in words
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
        boolean payable) {}
