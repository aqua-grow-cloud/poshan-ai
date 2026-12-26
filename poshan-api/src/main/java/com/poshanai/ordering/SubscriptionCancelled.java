package com.poshanai.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** @param endWeek the first week that is no longer served */
public record SubscriptionCancelled(
        UUID eventId,
        UUID userId,
        String market,
        String contractNo,
        Instant receivedAt,
        LocalDate endWeek,
        EndCause cause) {}
