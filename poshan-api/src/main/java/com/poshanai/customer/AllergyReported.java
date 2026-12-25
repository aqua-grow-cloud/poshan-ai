package com.poshanai.customer;

import java.util.UUID;

/** Somebody who will eat the meals has an allergy after all. Says that it is so, never which one. */
public record AllergyReported(UUID eventId, UUID userId) {}
