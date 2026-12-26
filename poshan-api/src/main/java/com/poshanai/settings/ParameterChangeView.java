package com.poshanai.settings;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ParameterChangeView(
        UUID id,
        BusinessParameter parameter,
        @Schema(nullable = true) String market,
        @Schema(nullable = true) UUID areaId,
        String previousValue,
        String value,
        LocalDate effectiveFrom,
        ChangeStatus status,
        String proposedBy,
        Instant proposedAt,
        @Schema(nullable = true) String decidedBy,
        @Schema(nullable = true) Instant decidedAt) {}
