package com.poshanai.family;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.family.internal.FamilyGroupRepository;
import com.poshanai.family.internal.FamilyInvitation;
import com.poshanai.family.internal.FamilyInvitationRepository;
import com.poshanai.family.internal.InvitationTokens;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Join links of one family. Every method takes the family id, so a link of another family is never
 * reachable: an id that does not belong to that family is "not found".
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class InvitationService {

    private static final Duration VALIDITY = Duration.ofDays(7);

    private final FamilyInvitationRepository familyInvitationRepository;
    private final FamilyGroupRepository familyGroupRepository;
    private final InvitationTokens invitationTokens;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public IssuedInvitation issue(UUID familyGroupId, FamilyRole role, String label, UUID actorUserId) {
        familyGroupRepository
                .findById(familyGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("This family does not exist."));
        Instant now = clock.instant();
        String token = invitationTokens.newToken();
        FamilyInvitation invitation = familyInvitationRepository.save(FamilyInvitation.issue(
                familyGroupId,
                role,
                label == null ? "" : label.strip(),
                invitationTokens.hash(token),
                now.plus(VALIDITY),
                actorUserId,
                now));
        audit(AuditAction.INVITATION_CREATED, actorUserId, invitation);
        return new IssuedInvitation(toView(invitation, now), token);
    }

    @Transactional(readOnly = true)
    public List<InvitationView> list(UUID familyGroupId) {
        Instant now = clock.instant();
        return familyInvitationRepository.findByFamilyGroupIdOrderByCreatedAtDesc(familyGroupId).stream()
                .map(invitation -> toView(invitation, now))
                .toList();
    }

    /** A new secret and a fresh 7 days; the previous link stops working at once. */
    @Transactional
    public IssuedInvitation renew(UUID familyGroupId, UUID invitationId, UUID actorUserId) {
        FamilyInvitation invitation = find(familyGroupId, invitationId);
        Instant now = clock.instant();
        String token = invitationTokens.newToken();
        invitation.renew(invitationTokens.hash(token), now.plus(VALIDITY), now);
        audit(AuditAction.INVITATION_RENEWED, actorUserId, invitation);
        return new IssuedInvitation(toView(invitation, now), token);
    }

    @Transactional
    public void revoke(UUID familyGroupId, UUID invitationId, UUID actorUserId) {
        FamilyInvitation invitation = find(familyGroupId, invitationId);
        invitation.revoke(clock.instant());
        audit(AuditAction.INVITATION_REVOKED, actorUserId, invitation);
    }

    private FamilyInvitation find(UUID familyGroupId, UUID invitationId) {
        return familyInvitationRepository
                .findByIdAndFamilyGroupId(invitationId, familyGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("This link does not exist."));
    }

    private void audit(AuditAction action, UUID actorUserId, FamilyInvitation invitation) {
        auditService.record(
                action,
                actorUserId,
                invitation.getFamilyGroupId(),
                "family_invitation",
                invitation.getId(),
                Map.of("role", invitation.getRole().name()));
    }

    private static InvitationView toView(FamilyInvitation invitation, Instant now) {
        return new InvitationView(
                invitation.getId(),
                invitation.getRole(),
                invitation.getLabel(),
                invitation.stateAt(now),
                invitation.getExpiresAt());
    }
}
