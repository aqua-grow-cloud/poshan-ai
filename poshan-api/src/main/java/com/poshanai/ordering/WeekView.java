package com.poshanai.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** @param totalCents what the week costs as it stands now; fixed once it is locked or paid */
public record WeekView(
        LocalDate week,
        String market,
        WeekStatus status,
        boolean paid,
        boolean changeable,
        Instant lockAt,
        int deliveryFeeCents,
        int totalCents,
        List<WeekMealView> meals) {}
