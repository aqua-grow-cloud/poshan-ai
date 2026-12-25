package com.poshanai.fulfilment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Who handed over what to whom (FR-PRP-004). */
public record HandoverView(
        String runCode,
        RunStatus status,
        String courier,
        String driver,
        Instant pickupAt,
        int expectedBoxes,
        List<HandoverBox> boxes,
        @Schema(nullable = true) String confirmedByKitchen,
        @Schema(nullable = true) Instant kitchenConfirmedAt,
        @Schema(nullable = true) String confirmedByDriver,
        @Schema(nullable = true) Instant driverConfirmedAt,
        @Schema(nullable = true) Integer boxesHandedOver,
        @Schema(nullable = true) BigDecimal celsius) {}
