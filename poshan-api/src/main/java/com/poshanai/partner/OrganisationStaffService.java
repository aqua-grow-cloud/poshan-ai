package com.poshanai.partner;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.partner.internal.Kitchen;
import com.poshanai.partner.internal.KitchenRepository;
import com.poshanai.partner.internal.Organisation;
import com.poshanai.partner.internal.OrganisationInvitation;
import com.poshanai.partner.internal.OrganisationInvitationRepository;
import com.poshanai.partner.internal.OrganisationMembership;
import com.poshanai.partner.internal.OrganisationMembershipRepository;
import com.poshanai.partner.internal.OrganisationMembershipStatus;
import com.poshanai.partner.internal.OrganisationRepository;
import com.poshanai.partner.internal.VerificationRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.platform.SecretTokens;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owners inviting colleagues and deciding what they may do. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class OrganisationStaffService {

    private final OrganisationInvitationRepository organisationInvitationRepository;
    private final OrganisationMembershipRepository organisationMembershipRepository;
    private final OrganisationRepository organisationRepository;
    private final VerificationRepository verificationRepository;
    private final KitchenRepository kitchenRepository;
    private final OrganisationAccessService organisationAccessService;
    private final OrganisationService organisationService;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ColleagueView> colleagues(AccountView caller, UUID organisationId) {
        organisationAccessService.requireOwner(caller, organisationId);
        List<OrganisationMembership> memberships =
                organisationMembershipRepository.findByOrganisationIdAndStatusOrderByJoinedAt(
                        organisationId, OrganisationMembershipStatus.ACTIVE);
        Map<UUID, String> names = userAccountService.displayNames(
                memberships.stream().map(OrganisationMembership::getUserId).toList());
        return memberships.stream()
                .map(membership -> new ColleagueView(
                        membership.getUserId(),
                        names.getOrDefault(membership.getUserId(), ""),
                        membership.getRole(),
                        membership.isOwner() || membership.isMayAcceptWork(),
                        membership.getHygieneConfirmedAt() != null,
                        Set.copyOf(membership.getKitchenIds())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrganisationInvitationView> openInvitations(AccountView caller, UUID organisationId) {
        organisationAccessService.requireOwner(caller, organisationId);
        return organisationInvitationRepository
                .findByOrganisationIdAndStatusOrderByCreatedAt(organisationId, InvitationState.OPEN)
                .stream()
                .filter(invitation -> invitation.isOpenAt(clock.instant()))
                .map(OrganisationStaffService::toView)
                .toList();
    }

    @Transactional
    public OrganisationInvitationView invite(
            AccountView caller,
            UUID organisationId,
            String email,
            OrganisationRole role,
            boolean mayAcceptWork,
            Set<UUID> kitchenIds) {
        organisationAccessService.requireOwner(caller, organisationId);
        if (verificationRepository.findByOrganisationId(organisationId).stream()
                .noneMatch(verification -> verification.getStatus() == VerificationStatus.APPROVED)) {
            throw new BusinessRuleViolationException("You can invite colleagues once your organisation is approved.");
        }
        requireOwnKitchens(organisationId, kitchenIds);
        OrganisationInvitation invitation = organisationInvitationRepository.save(new OrganisationInvitation(
                organisationId,
                email.strip().toLowerCase(Locale.ROOT),
                role,
                mayAcceptWork,
                kitchenIds,
                caller.id(),
                clock.instant()));
        auditService.recordForOrganisation(
                AuditAction.ORGANISATION_INVITATION_CREATED,
                caller.id(),
                organisationId,
                "organisation_invitation",
                invitation.getId(),
                Map.of("role", role.name()));
        applicationEventPublisher.publishEvent(new OrganisationInvited(Ids.newId(), invitation.getId()));
        return toView(invitation);
    }

    /** Makes the secret for the mail that is about to go out; empty when the invitation is no longer open. */
    @Transactional
    public Optional<InvitationMail> prepareMail(UUID invitationId) {
        return organisationInvitationRepository
                .findById(invitationId)
                .filter(invitation -> invitation.isOpenAt(clock.instant()))
                .map(invitation -> {
                    String token = SecretTokens.newToken();
                    invitation.useToken(SecretTokens.hash(token));
                    String name = organisationRepository
                            .findById(invitation.getOrganisationId())
                            .map(Organisation::getName)
                            .orElse("");
                    return new InvitationMail(invitation.getEmail(), name, token);
                });
    }

    @Transactional
    public void revoke(AccountView caller, UUID organisationId, UUID invitationId) {
        organisationAccessService.requireOwner(caller, organisationId);
        organisationInvitationRepository
                .findByIdAndOrganisationId(invitationId, organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("This invitation does not exist."))
                .revoke();
        auditService.recordForOrganisation(
                AuditAction.ORGANISATION_INVITATION_REVOKED,
                caller.id(),
                organisationId,
                "organisation_invitation",
                invitationId,
                Map.of());
    }

    /** Only the person the invitation was sent to can use it: a forwarded link does not work for anybody else. */
    @Transactional
    public void accept(AccountView caller, String token) {
        userAccountService.requireVerifiedEmail(caller.id());
        OrganisationInvitation invitation = organisationInvitationRepository
                .findByTokenHash(SecretTokens.hash(token))
                .filter(found -> found.isOpenAt(clock.instant()))
                .filter(found -> found.getEmail().equalsIgnoreCase(caller.email()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "This invitation is not valid for your account. Ask for a new one."));
        organisationService.addMember(
                invitation.getOrganisationId(), caller.id(), invitation.getRole(), invitation.getInvitedBy());
        membership(invitation.getOrganisationId(), caller.id())
                .limitTo(invitation.isMayAcceptWork(), invitation.getKitchenIds(), clock.instant());
        invitation.accept();
        auditService.recordForOrganisation(
                AuditAction.ORGANISATION_INVITATION_ACCEPTED,
                caller.id(),
                invitation.getOrganisationId(),
                "organisation_invitation",
                invitation.getId(),
                Map.of());
    }

    @Transactional
    public void changeAccess(
            AccountView caller, UUID organisationId, UUID userId, boolean mayAcceptWork, Set<UUID> kitchenIds) {
        organisationAccessService.requireOwner(caller, organisationId);
        requireOwnKitchens(organisationId, kitchenIds);
        membership(organisationId, userId).limitTo(mayAcceptWork, kitchenIds, clock.instant());
        auditService.recordForOrganisation(
                AuditAction.ORGANISATION_MEMBER_CHANGED,
                caller.id(),
                organisationId,
                "user_account",
                userId,
                Map.of("mayAcceptWork", String.valueOf(mayAcceptWork), "kitchens", kitchenIds.toString()));
    }

    /** Takes effect with the next request of that person: every request looks the membership up again. */
    @Transactional
    public void remove(AccountView caller, UUID organisationId, UUID userId) {
        organisationAccessService.requireOwner(caller, organisationId);
        organisationService.removeMember(organisationId, userId, caller.id());
    }

    /** The person confirms that their own hygiene instruction is valid; without it they handle no food here. */
    @Transactional
    public void confirmHygiene(AccountView caller, UUID organisationId) {
        organisationAccessService.requireMember(caller, organisationId);
        membership(organisationId, caller.id()).confirmHygiene(clock.instant());
        auditService.recordForOrganisation(
                AuditAction.HYGIENE_CONFIRMED, caller.id(), organisationId, "user_account", caller.id(), Map.of());
    }

    /** Whom to write to about an organisation. */
    @Transactional(readOnly = true)
    public List<UUID> ownersOf(UUID organisationId) {
        return organisationMembershipRepository
                .findByOrganisationIdAndStatusOrderByJoinedAt(organisationId, OrganisationMembershipStatus.ACTIVE)
                .stream()
                .filter(OrganisationMembership::isOwner)
                .map(OrganisationMembership::getUserId)
                .toList();
    }

    private OrganisationMembership membership(UUID organisationId, UUID userId) {
        return organisationMembershipRepository
                .findByOrganisationIdAndUserIdAndStatus(organisationId, userId, OrganisationMembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("This person does not work for the organisation."));
    }

    private void requireOwnKitchens(UUID organisationId, Set<UUID> kitchenIds) {
        Set<UUID> own = kitchenRepository.findByOrganisationIdOrderByName(organisationId).stream()
                .map(Kitchen::getId)
                .collect(Collectors.toSet());
        if (!own.containsAll(kitchenIds)) {
            throw new ResourceNotFoundException("This kitchen does not exist.");
        }
    }

    private static OrganisationInvitationView toView(OrganisationInvitation invitation) {
        return new OrganisationInvitationView(
                invitation.getId(),
                invitation.getEmail(),
                invitation.getRole(),
                invitation.isMayAcceptWork(),
                Set.copyOf(invitation.getKitchenIds()),
                invitation.getExpiresAt());
    }
}
