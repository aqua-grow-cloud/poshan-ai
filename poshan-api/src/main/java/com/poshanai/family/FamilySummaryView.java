package com.poshanai.family;

import java.time.Instant;
import java.util.UUID;

/** One row of the operator's list of families. */
public record FamilySummaryView(
        UUID id, String name, Instant createdAt, long memberCount, long pendingInvitationCount) {}
