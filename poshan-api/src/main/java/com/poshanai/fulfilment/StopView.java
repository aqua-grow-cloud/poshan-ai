package com.poshanai.fulfilment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * One stop of a run.
 *
 * @param address null for everybody but the driver, and again some time after the delivery
 * @param note something to know before handing over, or why it failed
 */
public record StopView(
        UUID id,
        int stopNo,
        String boxCode,
        String postcode,
        DeliveryStatus status,
        boolean scannedByKitchen,
        boolean scannedByDriver,
        @Schema(nullable = true) Instant expectedAt,
        @Schema(nullable = true) Instant contactedAt,
        @Schema(nullable = true) Instant finishedAt,
        @Schema(nullable = true) DeliveryProof proof,
        @Schema(nullable = true) DeliveryFailure failure,
        @Schema(nullable = true) String note,
        @Schema(nullable = true) DeliveryAddress address) {}
