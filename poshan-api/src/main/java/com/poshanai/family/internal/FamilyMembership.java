package com.poshanai.family.internal;

import com.poshanai.family.FamilyRole;
import com.poshanai.platform.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "family", name = "family_membership")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FamilyMembership extends AssignedIdEntity {

    @Column(name = "family_group_id", nullable = false, updatable = false)
    private UUID familyGroupId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FamilyRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MembershipStatus status;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public boolean isAdmin() {
        return role == FamilyRole.FAMILY_ADMIN;
    }

    public void remove(Instant now) {
        this.status = MembershipStatus.REMOVED;
        this.updatedAt = now;
    }
}
