package com.poshanai.audit;

import com.poshanai.audit.internal.AuditEvent;
import com.poshanai.platform.Ids;
import jakarta.persistence.EntityManager;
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

    private final EntityManager entityManager;
    private final JsonMapper json;

    AuditLog(EntityManager entityManager, JsonMapper json) {
        this.entityManager = entityManager;
        this.json = json;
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
        entityManager.persist(new AuditEvent(
                Ids.newId(),
                actorUserId,
                familyGroupId,
                action.name(),
                targetType,
                targetId,
                json.writeValueAsString(metadata == null ? Map.of() : metadata)));
    }
}
