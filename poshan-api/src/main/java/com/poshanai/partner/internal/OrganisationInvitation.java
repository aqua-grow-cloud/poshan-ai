package com.poshanai.partner.internal;

import com.poshanai.partner.InvitationState;
import com.poshanai.partner.OrganisationRole;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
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
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "partner", name = "organisation_invitation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrganisationInvitation extends AssignedIdEntity {

    private static final Duration VALIDITY = Duration.ofDays(7);

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(nullable = false, updatable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OrganisationRole role;

    @Column(name = "may_accept_work", nullable = false, updatable = false)
    private boolean mayAcceptWork;

    @ElementCollection
    @CollectionTable(schema = "partner", name = "invitation_kitchen", joinColumns = @JoinColumn(name = "invitation_id"))
    @Column(name = "kitchen_id", nullable = false)
    private Set<UUID> kitchenIds = new HashSet<>();

    @Column(name = "token_hash")
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvitationState status;

    @Column(name = "invited_by", nullable = false, updatable = false)
    private UUID invitedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Version
    private Long version;

    public OrganisationInvitation(
            UUID organisationId,
            String email,
            OrganisationRole role,
            boolean mayAcceptWork,
            Set<UUID> kitchenIds,
            UUID invitedBy,
            Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.email = email;
        this.role = role;
        this.mayAcceptWork = mayAcceptWork;
        this.kitchenIds.addAll(kitchenIds);
        this.status = InvitationState.OPEN;
        this.invitedBy = invitedBy;
        this.createdAt = now;
        this.expiresAt = now.plus(VALIDITY);
    }

    public void useToken(String hash) {
        this.tokenHash = hash;
    }

    public boolean isOpenAt(Instant now) {
        return status == InvitationState.OPEN && now.isBefore(expiresAt);
    }

    public void accept() {
        this.status = InvitationState.ACCEPTED;
    }

    public void revoke() {
        if (status != InvitationState.OPEN) {
            throw new BusinessRuleViolationException("This invitation has already been used or withdrawn.");
        }
        this.status = InvitationState.REVOKED;
    }
}
