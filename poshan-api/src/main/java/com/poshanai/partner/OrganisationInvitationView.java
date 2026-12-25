package com.poshanai.partner;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record OrganisationInvitationView(
        UUID id, String email, OrganisationRole role, boolean mayAcceptWork, Set<UUID> kitchenIds, Instant expiresAt) {}
