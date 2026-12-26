package com.poshanai.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

public record RefundView(
        UUID id,
        RefundStatus status,
        String market,
        int amountCents,
        String reason,
        @Schema(nullable = true) UUID requestedBy,
        Instant createdAt) {}
