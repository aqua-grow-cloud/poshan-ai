package com.poshanai.audit;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEntryView(
        UUID id,
        Instant occurredAt,
        String action,
        @Schema(nullable = true) UUID actorUserId,
        @Schema(nullable = true) UUID organisationId,
        String targetType,
        @Schema(nullable = true) UUID targetId,
        Map<String, String> details) {}
