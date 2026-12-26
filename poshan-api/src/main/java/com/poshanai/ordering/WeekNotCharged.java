package com.poshanai.ordering;

import java.time.LocalDate;
import java.util.UUID;

/** We could not announce the payment in time, so the week was given up. The customer did nothing wrong. */
public record WeekNotCharged(UUID eventId, UUID userId, LocalDate week) {}
