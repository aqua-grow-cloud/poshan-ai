package com.poshanai.customer;

import java.util.UUID;

/** The customer's wishes changed, so meals that were already planned have to be checked again. */
public record DietaryProfileChanged(UUID eventId, UUID userId) {}
