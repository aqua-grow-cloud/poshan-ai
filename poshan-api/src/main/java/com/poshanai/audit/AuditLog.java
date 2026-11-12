package com.poshanai.audit;

import com.poshanai.audit.internal.AuditEvent;
import com.poshanai.audit.internal.AuditEventRepository;
import com.poshanai.platform.Ids;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes audit events inside the caller's transaction, so an action and its audit row commit or roll
 * back together. Calling it without a transaction is a programming error and fails.
 */
@Service
public class AuditLog {

    private final AuditEventRepository events;
    private final JsonMapper json;
    private final Clock clock;

    AuditLog(AuditEventRepository events, JsonMapper json, Clock clock) {
        this.events = events;
        this.json = json;
        this.clock = clock;
    }

    /**
     * @param familyGroupId the tenant the action belongs to, or null for platform-level actions
     * @param metadata short, non-sensitive facts only; never tokens, passwords or nutrition values
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            AuditAction action,
            UUID actorUserId,
            UUID familyGroupId,
            String targetType,
            UUID targetId,
            Map<String, String> metadata) {
        events.save(new AuditEvent(
                Ids.newId(),
                actorUserId,
                familyGroupId,
                action.name(),
                targetType,
                targetId,
                clock.instant(),
                json.writeValueAsString(metadata == null ? Map.of() : metadata)));
    }
}
