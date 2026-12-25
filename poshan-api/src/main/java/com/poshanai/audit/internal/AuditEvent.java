package com.poshanai.audit.internal;

import com.poshanai.platform.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Insert-only, so there are no getters: nothing in the application reads these rows back. */
@Entity
@Table(schema = "audit", name = "audit_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEvent extends AssignedIdEntity {

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "family_group_id", updatable = false)
    private UUID familyGroupId;

    /** The partner organisation the action belongs to, in the commercial service. */
    @Column(name = "organisation_id", updatable = false)
    private UUID organisationId;

    @Column(nullable = false, updatable = false)
    private String action;

    @Column(name = "target_type", nullable = false, updatable = false)
    private String targetType;

    @Column(name = "target_id", updatable = false)
    private UUID targetId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false, columnDefinition = "jsonb")
    private String metadata;

    private AuditEvent(
            UUID id,
            String action,
            UUID actorUserId,
            UUID familyGroupId,
            String targetType,
            UUID targetId,
            Instant occurredAt,
            String metadata) {
        super(id);
        this.action = action;
        this.actorUserId = actorUserId;
        this.familyGroupId = familyGroupId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.occurredAt = occurredAt;
        this.metadata = metadata;
    }

    public AuditEvent inOrganisation(UUID organisationId) {
        this.organisationId = organisationId;
        return this;
    }

    public static AuditEvent occurred(
            UUID id,
            String action,
            UUID actorUserId,
            UUID familyGroupId,
            String targetType,
            UUID targetId,
            Instant occurredAt,
            String metadata) {
        return new AuditEvent(id, action, actorUserId, familyGroupId, targetType, targetId, occurredAt, metadata);
    }
}
