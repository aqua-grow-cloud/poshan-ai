package com.poshanai.audit.internal;

import com.poshanai.platform.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(schema = "audit", name = "audit_event")
public class AuditEvent extends AssignedIdEntity {

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "family_group_id", updatable = false)
    private UUID familyGroupId;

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

    protected AuditEvent() {}

    public AuditEvent(
            UUID id,
            UUID actorUserId,
            UUID familyGroupId,
            String action,
            String targetType,
            UUID targetId,
            Instant occurredAt,
            String metadata) {
        super(id);
        this.actorUserId = actorUserId;
        this.familyGroupId = familyGroupId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.occurredAt = occurredAt;
        this.metadata = metadata;
    }
}
