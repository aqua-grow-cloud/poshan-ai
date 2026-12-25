package com.poshanai.fulfilment;

import com.poshanai.ordering.MealStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/** One portion on its way from the kitchen to a person, with what went into it. */
public record TracedMeal(
        String boxCode,
        String name,
        LocalDate serviceDate,
        String kitchen,
        MealStatus status,
        String customer,
        String email,
        @Schema(nullable = true) String phone,
        List<TracedLot> lots,
        List<String> lotsNotRecorded) {}
