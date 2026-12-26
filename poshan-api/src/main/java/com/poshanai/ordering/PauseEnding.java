package com.poshanai.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PauseEnding(UUID eventId, UUID userId, String market, LocalDate week, Instant nextChargeAt) {}
