package com.poshanai.family;

import java.time.Instant;
import java.util.UUID;

/** A join link without its secret. */
public record InvitationView(UUID id, FamilyRole role, String label, InvitationState state, Instant expiresAt) {}
