package com.poshanai.ordering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The proof of a cancellation. The id is the secret that lets the sender open it again. */
public record CancellationReceipt(
        UUID id,
        String name,
        String contractNo,
        Instant receivedAt,
        CancellationStatus status,
        @Schema(nullable = true) LocalDate endWeek) {}
