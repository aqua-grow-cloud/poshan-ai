package com.poshanai.partner.internal;

import com.poshanai.partner.OrganisationRole;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "partner", name = "organisation_membership")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrganisationMembership extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrganisationRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrganisationMembershipStatus status;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "may_accept_work", nullable = false)
    private boolean mayAcceptWork;

    @Column(name = "hygiene_confirmed_at")
    private Instant hygieneConfirmedAt;

    /** The kitchens a member of staff works in. An owner reaches all of them without being listed here. */
    @ElementCollection
    @CollectionTable(schema = "partner", name = "membership_kitchen", joinColumns = @JoinColumn(name = "membership_id"))
    @Column(name = "kitchen_id", nullable = false)
    private Set<UUID> kitchenIds = new HashSet<>();

    @Version
    private Long version;

    private OrganisationMembership(UUID organisationId, UUID userId, OrganisationRole role, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.userId = userId;
        this.role = role;
        this.status = OrganisationMembershipStatus.ACTIVE;
        this.joinedAt = now;
        this.updatedAt = now;
    }

    public static OrganisationMembership activeMember(
            UUID organisationId, UUID userId, OrganisationRole role, Instant now) {
        return new OrganisationMembership(organisationId, userId, role, now);
    }

    public boolean isOwner() {
        return role == OrganisationRole.OWNER;
    }

    public void limitTo(boolean mayAcceptWork, Set<UUID> kitchenIds, Instant now) {
        this.mayAcceptWork = mayAcceptWork;
        this.kitchenIds.clear();
        this.kitchenIds.addAll(kitchenIds);
        this.updatedAt = now;
    }

    public void confirmHygiene(Instant now) {
        this.hygieneConfirmedAt = now;
        this.updatedAt = now;
    }

    public void remove(Instant now) {
        this.status = OrganisationMembershipStatus.REMOVED;
        this.updatedAt = now;
    }
}
