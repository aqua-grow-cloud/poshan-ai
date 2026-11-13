package com.poshanai.family;

import java.time.Instant;
import java.util.UUID;

/** A member as admins and the operator see them: name and role only, no contact details. */
public record MemberView(UUID userId, String displayName, FamilyRole role, Instant joinedAt) {}
