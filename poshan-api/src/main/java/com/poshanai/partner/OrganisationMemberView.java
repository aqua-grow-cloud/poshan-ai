package com.poshanai.partner;

import java.time.Instant;
import java.util.UUID;

/** A member as colleagues and the operator see them: name and role only, no contact details. */
public record OrganisationMemberView(UUID userId, String displayName, OrganisationRole role, Instant joinedAt) {}
