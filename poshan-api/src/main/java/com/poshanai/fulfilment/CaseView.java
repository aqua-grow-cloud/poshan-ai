package com.poshanai.fulfilment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CaseView(
        UUID id,
        CaseKind kind,
        boolean critical,
        String cause,
        UUID areaId,
        String market,
        LocalDate week,
        Instant deadline,
        long minutesLeft,
        int meals,
        int unsettledMeals,
        @Schema(nullable = true) String owner) {}
