package com.poshanai.fulfilment;

import com.poshanai.servicearea.DeliveryWindow;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A box as the kitchen sees it: a code and a first name, never an address (BR-40). */
public record BoxView(
        String code,
        String firstName,
        LocalDate serviceDate,
        DeliveryWindow window,
        Instant pickupAt,
        BoxStatus status,
        boolean needsCheck,
        List<BoxMealView> meals) {}
