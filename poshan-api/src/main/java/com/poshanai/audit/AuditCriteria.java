package com.poshanai.audit;

import java.time.Instant;
import java.util.UUID;

/** All given conditions have to hold; null means any. */
public record AuditCriteria(UUID targetId, UUID actorUserId, String action, Instant from, Instant to) {}
