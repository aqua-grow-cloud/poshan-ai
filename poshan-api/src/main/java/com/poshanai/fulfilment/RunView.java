package com.poshanai.fulfilment;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A run as its delivery partner sees it.
 *
 * @param code the driver shows it in the kitchen
 * @param takenOver the boxes are with a driver who broke down, not in the kitchen
 * @param mine the reader drives it
 * @param payCents for every delivered box
 */
public record RunView(
        UUID id,
        String code,
        RunStatus status,
        String kitchen,
        String kitchenAddress,
        String kitchenPhone,
        boolean takenOver,
        LocalDate serviceDate,
        Instant pickupAt,
        Instant windowFrom,
        Instant windowTo,
        UUID driverId,
        String driver,
        boolean mine,
        int payCents,
        boolean kitchenConfirmed,
        boolean driverConfirmed,
        List<StopView> stops) {}
