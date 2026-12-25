package com.poshanai.audit;

import com.poshanai.audit.internal.AuditEvent;
import com.poshanai.audit.internal.AuditEventRepository;
import com.poshanai.platform.Ids;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes audit events inside the caller's transaction, so an action and its audit row commit or roll
 * back together. Calling it without a transaction is a programming error and fails.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AuditService {

    private final AuditEventRepository auditEventRepository;
    private final JsonMapper jsonMapper;
    private final Clock clock;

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
        auditEventRepository.save(AuditEvent.occurred(
                Ids.newId(),
                action.name(),
                actorUserId,
                familyGroupId,
                targetType,
                targetId,
                clock.instant(),
                jsonMapper.writeValueAsString(metadata == null ? Map.of() : metadata)));
    }

    /** The same for an action that belongs to a partner organisation. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordForOrganisation(
            AuditAction action,
            UUID actorUserId,
            UUID organisationId,
            String targetType,
            UUID targetId,
            Map<String, String> metadata) {
        auditEventRepository.save(
                event(action, actorUserId, targetType, targetId, metadata).inOrganisation(organisationId));
    }

    /** Notes an attempt that is being refused, in a transaction of its own, because the caller's is rolled back. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRefusal(UUID actorUserId, String targetType, UUID targetId) {
        auditEventRepository.save(event(AuditAction.ACCESS_REFUSED, actorUserId, targetType, targetId, Map.of()));
    }

    private AuditEvent event(
            AuditAction action, UUID actorUserId, String targetType, UUID targetId, Map<String, String> metadata) {
        return AuditEvent.occurred(
                Ids.newId(),
                action.name(),
                actorUserId,
                null,
                targetType,
                targetId,
                clock.instant(),
                jsonMapper.writeValueAsString(metadata));
    }
}
