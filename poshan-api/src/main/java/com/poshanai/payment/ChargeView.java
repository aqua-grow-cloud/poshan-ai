package com.poshanai.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record ChargeView(
        UUID id,
        ChargeStatus status,
        int amountCents,
        int refundedCents,
        int attempts,
        @Schema(nullable = true) String actionUrl) {}
