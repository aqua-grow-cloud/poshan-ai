package com.poshanai.fulfilment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record RunOfferView(
        String courier,
        OfferStatus status,
        Instant sentAt,
        Instant respondBy,
        @Schema(nullable = true) String answer) {}
