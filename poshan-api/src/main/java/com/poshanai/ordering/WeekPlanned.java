package com.poshanai.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The customer can see and change the meals of this week from now on. */
public record WeekPlanned(UUID eventId, UUID userId, String market, LocalDate week, Instant lockAt) {}
