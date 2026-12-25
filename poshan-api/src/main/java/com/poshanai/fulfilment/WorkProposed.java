package com.poshanai.fulfilment;

import java.time.Instant;
import java.util.UUID;

/** A kitchen has new work to answer. */
public record WorkProposed(
        UUID eventId, UUID organisationId, UUID kitchenId, String kitchen, int portions, Instant respondBy) {}
