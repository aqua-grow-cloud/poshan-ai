package com.poshanai.family;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** A join link without its secret. */
public record InvitationView(
        UUID id, FamilyRole role, @Schema(nullable = true) String label, InvitationState state, Instant expiresAt) {}
