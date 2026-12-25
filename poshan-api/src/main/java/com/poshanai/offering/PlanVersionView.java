package com.poshanai.offering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PlanVersionView(
        UUID id,
        UUID planId,
        UUID organisationId,
        int versionNo,
        long editVersion,
        ContentStatus status,
        @Schema(nullable = true) String reason,
        @Schema(nullable = true) LocalDate firstWeek,
        @Schema(nullable = true) LocalDate retiredFrom,
        PlanInput content,
        List<DayNutrition> dailyNutrition,
        List<String> problems,
        List<String> claims) {}
