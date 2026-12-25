package com.poshanai.fulfilment;

import com.poshanai.offering.MealCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record OperatorBatchView(
        UUID id,
        UUID kitchenId,
        String kitchen,
        String name,
        MealCategory category,
        LocalDate serviceDate,
        LocalDate productionDate,
        int portions,
        BatchStatus status,
        String why,
        @Schema(nullable = true) String reason,
        @Schema(nullable = true) Instant respondBy,
        boolean held) {}
