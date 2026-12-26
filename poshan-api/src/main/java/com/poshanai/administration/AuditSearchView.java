package com.poshanai.administration;

import com.poshanai.audit.AuditEntryView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** @param actor the name of who did it; null when the system did, or when the account no longer exists */
public record AuditSearchView(
        UUID id,
        Instant occurredAt,
        String action,
        @Schema(nullable = true) UUID actorUserId,
        @Schema(nullable = true) String actor,
        @Schema(nullable = true) UUID organisationId,
        String targetType,
        @Schema(nullable = true) UUID targetId,
        Map<String, String> details) {

    static AuditSearchView of(AuditEntryView entry, Map<UUID, String> names) {
        return new AuditSearchView(
                entry.id(),
                entry.occurredAt(),
                entry.action(),
                entry.actorUserId(),
                entry.actorUserId() == null ? null : names.get(entry.actorUserId()),
                entry.organisationId(),
                entry.targetType(),
                entry.targetId(),
                entry.details());
    }
}
