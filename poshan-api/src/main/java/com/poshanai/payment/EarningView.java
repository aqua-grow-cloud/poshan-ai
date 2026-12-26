package com.poshanai.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

public record EarningView(
        UUID id,
        UUID organisationId,
        String organisation,
        String market,
        EarningKind kind,
        LocalDate day,
        String description,
        int amountCents,
        EarningStatus status,
        @Schema(nullable = true) String dispute,
        @Schema(nullable = true) String answer,
        @Schema(nullable = true) UUID statementId) {}
