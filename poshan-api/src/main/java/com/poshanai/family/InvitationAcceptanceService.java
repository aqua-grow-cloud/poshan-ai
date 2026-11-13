package com.poshanai.family;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.family.internal.FamilyInvitation;
import com.poshanai.family.internal.FamilyInvitationRepository;
import com.poshanai.family.internal.FamilyMembership;
import com.poshanai.family.internal.FamilyMembershipRepository;
import com.poshanai.family.internal.InvitationTokens;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.ConsentService;
import com.poshanai.identity.CurrentUser;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The database half of joining, in one transaction: account, consent, membership, the link marked used and
 * the audit event all happen together or not at all. The link row is locked, so of two people using one link
 * at once only the first gets in.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class InvitationAcceptanceService {

    private final FamilyInvitationRepository familyInvitationRepository;
    private final FamilyMembershipRepository familyMembershipRepository;
    private final InvitationTokens invitationTokens;
    private final UserAccountService userAccountService;
    private final ConsentService consentService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public void accept(String token, String loginId, String email, String displayName, String declarationVersion) {
        Instant now = clock.instant();
        FamilyInvitation invitation = familyInvitationRepository
                .findByTokenHashForUpdate(invitationTokens.hash(token))
                .orElseThrow(() -> new ResourceNotFoundException("This link is not valid."));
        invitation.requireOpenAt(now);

        CurrentUser newUser = new CurrentUser(loginId, email, displayName, List.of());
        userAccountService.provision(newUser);
        AccountView account = userAccountService.find(newUser);
        consentService.grantNoAllergyDeclaration(account.id(), declarationVersion);
        familyMembershipRepository.save(
                FamilyMembership.activeMember(invitation.getFamilyGroupId(), account.id(), invitation.getRole(), now));
        invitation.accept(account.id(), now);
        auditService.record(
                AuditAction.INVITATION_ACCEPTED,
                account.id(),
                invitation.getFamilyGroupId(),
                "family_invitation",
                invitation.getId(),
                Map.of("role", invitation.getRole().name()));
    }
}
