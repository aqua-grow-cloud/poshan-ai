package com.poshanai.ordering;

import java.time.LocalDate;
import java.util.UUID;

public record SubscriptionStarted(
        UUID eventId,
        UUID userId,
        String market,
        String contractNo,
        String planName,
        LocalDate startWeek,
        int paidCents) {}
