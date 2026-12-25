package com.poshanai.ordering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

public record MealProblemView(
        UUID id,
        UUID customerMealId,
        String meal,
        String description,
        boolean photoPresent,
        ProblemStatus status,
        @Schema(nullable = true) Integer refundPercent,
        @Schema(nullable = true) String answer,
        Instant createdAt) {}
