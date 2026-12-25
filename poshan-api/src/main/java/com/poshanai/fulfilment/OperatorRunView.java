package com.poshanai.fulfilment;

import com.poshanai.servicearea.DeliveryWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * @param minutes estimated time for all stops
 * @param tooLong does not fit the window or the vehicle and has to be split before it can be confirmed
 */
public record OperatorRunView(
        UUID id,
        String code,
        RunStatus status,
        String kitchen,
        LocalDate serviceDate,
        DeliveryWindow window,
        Instant pickupAt,
        long minutes,
        boolean tooLong,
        @Schema(nullable = true) String courier,
        @Schema(nullable = true) String driver,
        @Schema(nullable = true) String assignNote,
        @Schema(nullable = true) String note,
        List<StopView> stops,
        List<RunOfferView> offers) {}
