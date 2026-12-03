package com.poshanai.family.internal;

import com.poshanai.family.FamilyRole;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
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

    private FamilyMembership(UUID familyGroupId, UUID userId, FamilyRole role, Instant now) {
        super(Ids.newId());
        this.familyGroupId = familyGroupId;
        this.userId = userId;
        this.role = role;
        this.status = MembershipStatus.ACTIVE;
        this.joinedAt = now;
        this.updatedAt = now;
    }

    public static FamilyMembership activeMember(UUID familyGroupId, UUID userId, FamilyRole role, Instant now) {
        return new FamilyMembership(familyGroupId, userId, role, now);
    }

    public boolean isAdmin() {
        return role == FamilyRole.FAMILY_ADMIN;
    }

    public void changeRole(FamilyRole newRole, Instant now) {
        this.role = newRole;
        this.updatedAt = now;
    }

    public void remove(Instant now) {
        this.status = MembershipStatus.REMOVED;
        this.updatedAt = now;
    }
}
