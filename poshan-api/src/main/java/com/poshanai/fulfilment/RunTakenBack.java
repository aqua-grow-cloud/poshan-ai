package com.poshanai.fulfilment;

import java.time.Instant;
import java.util.UUID;

/** A partner no longer has a run it had accepted, or got one from an operator. */
public record RunTakenBack(UUID eventId, UUID organisationId, String code, Instant pickupAt, String reason) {}
