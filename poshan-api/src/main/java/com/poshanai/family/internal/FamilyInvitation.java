package com.poshanai.family.internal;

import com.poshanai.family.FamilyRole;
import com.poshanai.family.InvitationState;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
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

/** A join link. Holds only the hash of the token; the rules for what can happen to a link live here. */
@Entity
@Table(schema = "family", name = "family_invitation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FamilyInvitation extends AssignedIdEntity {

    @Column(name = "family_group_id", nullable = false, updatable = false)
    private UUID familyGroupId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private FamilyRole role;

    @Column(nullable = false, updatable = false)
    private String label;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvitationStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "accepted_by")
    private UUID acceptedBy;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Version
    private Long version;

    private FamilyInvitation(
            UUID familyGroupId,
            FamilyRole role,
            String label,
            String tokenHash,
            Instant expiresAt,
            UUID createdBy,
            Instant now) {
        super(Ids.newId());
        this.familyGroupId = familyGroupId;
        this.role = role;
        this.label = label;
        this.tokenHash = tokenHash;
        this.status = InvitationStatus.PENDING;
        this.expiresAt = expiresAt;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static FamilyInvitation issue(
            UUID familyGroupId,
            FamilyRole role,
            String label,
            String tokenHash,
            Instant expiresAt,
            UUID createdBy,
            Instant now) {
        return new FamilyInvitation(familyGroupId, role, label, tokenHash, expiresAt, createdBy, now);
    }

    public InvitationState stateAt(Instant now) {
        return switch (status) {
            case ACCEPTED -> InvitationState.ACCEPTED;
            case REVOKED -> InvitationState.REVOKED;
            case PENDING -> expiresAt.isAfter(now) ? InvitationState.PENDING : InvitationState.EXPIRED;
        };
    }

    /** A new secret and a fresh expiry for a link that is still open (pending or expired). The old link stops working. */
    public void renew(String newTokenHash, Instant newExpiresAt, Instant now) {
        requireNotFinished();
        this.tokenHash = newTokenHash;
        this.expiresAt = newExpiresAt;
        this.updatedAt = now;
    }

    /** Uses the link up. Refused, with the reason in plain words, unless it is open right now. */
    public void accept(UUID userId, Instant now) {
        requireOpenAt(now);
        this.status = InvitationStatus.ACCEPTED;
        this.acceptedBy = userId;
        this.acceptedAt = now;
        this.updatedAt = now;
    }

    /** What a person opening the link needs to hear when it cannot be used. */
    public void requireOpenAt(Instant now) {
        switch (stateAt(now)) {
            case PENDING -> {}
            case EXPIRED ->
                throw new BusinessRuleViolationException("This link has expired. Ask your admin for a new one.");
            case ACCEPTED -> throw new BusinessRuleViolationException("This link has already been used.");
            case REVOKED ->
                throw new BusinessRuleViolationException("This link was cancelled. Ask your admin for a new one.");
        }
    }

    public void revoke(Instant now) {
        if (status == InvitationStatus.REVOKED) {
            return;
        }
        requireNotFinished();
        this.status = InvitationStatus.REVOKED;
        this.updatedAt = now;
    }

    private void requireNotFinished() {
        if (status == InvitationStatus.ACCEPTED) {
            throw new BusinessRuleViolationException("This link was already used.");
        }
        if (status == InvitationStatus.REVOKED) {
            throw new BusinessRuleViolationException("This link was revoked. Create a new one.");
        }
    }
}
