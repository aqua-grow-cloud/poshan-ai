package com.poshanai.partner;

import java.util.UUID;

/** A partner was approved, asked for more, rejected, suspended or restored. */
public record VerificationDecided(
        UUID eventId,
        UUID organisationId,
        UUID kitchenId,
        VerificationStatus from,
        VerificationStatus to,
        String reason) {}
