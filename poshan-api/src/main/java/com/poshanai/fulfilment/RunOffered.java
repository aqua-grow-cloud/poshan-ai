package com.poshanai.fulfilment;

import java.time.Instant;
import java.util.UUID;

public record RunOffered(
        UUID eventId, UUID organisationId, String kitchen, Instant pickupAt, int boxes, Instant respondBy) {}
