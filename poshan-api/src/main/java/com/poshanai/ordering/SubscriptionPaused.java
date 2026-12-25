package com.poshanai.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record SubscriptionPaused(UUID eventId, UUID userId, LocalDate from, LocalDate until, Instant nextChargeAt) {}
