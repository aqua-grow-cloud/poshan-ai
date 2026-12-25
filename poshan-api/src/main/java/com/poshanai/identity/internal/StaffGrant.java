package com.poshanai.identity.internal;

import com.poshanai.identity.StaffPermission;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "identity", name = "staff_permission")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StaffGrant extends AssignedIdEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private StaffPermission permission;

    @Column(name = "granted_by", nullable = false, updatable = false)
    private UUID grantedBy;

    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    private StaffGrant(UUID userId, StaffPermission permission, UUID grantedBy, Instant now) {
        super(Ids.newId());
        this.userId = userId;
        this.permission = permission;
        this.grantedBy = grantedBy;
        this.grantedAt = now;
    }

    public static StaffGrant of(UUID userId, StaffPermission permission, UUID grantedBy, Instant now) {
        return new StaffGrant(userId, permission, grantedBy, now);
    }
}
