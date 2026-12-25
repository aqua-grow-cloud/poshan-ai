package com.poshanai.fulfilment;

import java.util.List;
import java.util.UUID;

/** A customer has already received food that must not be eaten. */
public record RecallIssued(UUID eventId, UUID userId, List<String> meals, String reason) {}
