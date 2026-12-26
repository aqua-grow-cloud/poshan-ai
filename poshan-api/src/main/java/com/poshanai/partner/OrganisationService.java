package com.poshanai.partner;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.UserAccountService;
import com.poshanai.market.MarketService;
import com.poshanai.partner.internal.Organisation;
import com.poshanai.partner.internal.OrganisationMembership;
import com.poshanai.partner.internal.OrganisationMembershipRepository;
import com.poshanai.partner.internal.OrganisationMembershipStatus;
import com.poshanai.partner.internal.OrganisationRepository;
import com.poshanai.partner.internal.Verification;
import com.poshanai.partner.internal.VerificationRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organisations and their members. It checks no permissions: callers go through {@link OrganisationAccessService}. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class OrganisationService {

    private final OrganisationRepository organisationRepository;
    private final OrganisationMembershipRepository organisationMembershipRepository;
    private final VerificationRepository verificationRepository;
    private final UserAccountService userAccountService;
    private final MarketService marketService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    List<MyOrganisationView> organisationsOf(UUID userId) {
        return organisationRepository.findByMember(userId, OrganisationMembershipStatus.ACTIVE);
    }

    @Transactional(readOnly = true)
    List<OrganisationView> all() {
        return organisationRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(OrganisationService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    OrganisationDetailView detail(UUID organisationId) {
        Organisation organisation =
                organisationRepository.findById(organisationId).orElseThrow(OrganisationService::unknownOrganisation);
        List<OrganisationMembership> memberships =
                organisationMembershipRepository.findByOrganisationIdAndStatusOrderByJoinedAt(
                        organisationId, OrganisationMembershipStatus.ACTIVE);
        Map<UUID, String> names = userAccountService.displayNames(
                memberships.stream().map(OrganisationMembership::getUserId).toList());
        return new OrganisationDetailView(
                toView(organisation),
                memberships.stream()
                        .map(membership -> new OrganisationMemberView(
                                membership.getUserId(),
                                names.getOrDefault(membership.getUserId(), ""),
                                membership.getRole(),
                                membership.getJoinedAt()))
                        .toList());
    }

    /** An organisation starts with its owner, so there is never one that nobody can act for. */
    @Transactional
    OrganisationView create(String marketCode, OrganisationType type, String name, UUID ownerUserId, UUID actorUserId) {
        String market = marketService.require(marketCode).code();
        Instant now = clock.instant();
        Organisation organisation =
                organisationRepository.save(Organisation.create(market, type, name.strip(), actorUserId, now));
        organisationMembershipRepository.save(
                OrganisationMembership.activeMember(organisation.getId(), ownerUserId, OrganisationRole.OWNER, now));
        if (type != OrganisationType.KITCHEN) {
            // Kitchens are checked one by one, each when it is added.
            verificationRepository.save(new Verification(organisation.getId(), null, type, now));
        }
        auditService.record(
                AuditAction.ORGANISATION_CREATED,
                actorUserId,
                null,
                "organisation",
                organisation.getId(),
                Map.of("market", market, "type", type.name(), "ownerUserId", ownerUserId.toString()));
        return toView(organisation);
    }

    @Transactional
    void addMember(UUID organisationId, UUID userId, OrganisationRole role, UUID actorUserId) {
        organisationRepository.findByIdForUpdate(organisationId).orElseThrow(OrganisationService::unknownOrganisation);
        if (organisationMembershipRepository
                .findByOrganisationIdAndUserIdAndStatus(organisationId, userId, OrganisationMembershipStatus.ACTIVE)
                .isPresent()) {
            throw new BusinessRuleViolationException("This person already works for the organisation.");
        }
        OrganisationMembership membership = organisationMembershipRepository.save(
                OrganisationMembership.activeMember(organisationId, userId, role, clock.instant()));
        auditService.record(
                AuditAction.ORGANISATION_MEMBER_ADDED,
                actorUserId,
                null,
                "organisation_membership",
                membership.getId(),
                Map.of("organisationId", organisationId.toString(), "role", role.name()));
    }

    /** An organisation always keeps an owner. Its row is locked so two removals cannot take the last two at once. */
    @Transactional
    void removeMember(UUID organisationId, UUID userId, UUID actorUserId) {
        organisationRepository.findByIdForUpdate(organisationId).orElseThrow(OrganisationService::unknownOrganisation);
        OrganisationMembership membership = organisationMembershipRepository
                .findByOrganisationIdAndUserIdAndStatus(organisationId, userId, OrganisationMembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("This person does not work for the organisation."));
        if (membership.isOwner()
                && organisationMembershipRepository.countByOrganisationIdAndRoleAndStatus(
                                organisationId, OrganisationRole.OWNER, OrganisationMembershipStatus.ACTIVE)
                        <= 1) {
            throw new BusinessRuleViolationException("An organisation needs at least one owner.");
        }
        membership.remove(clock.instant());
        auditService.record(
                AuditAction.ORGANISATION_MEMBER_REMOVED,
                actorUserId,
                null,
                "organisation_membership",
                membership.getId(),
                Map.of("organisationId", organisationId.toString()));
    }

    private static ResourceNotFoundException unknownOrganisation() {
        return new ResourceNotFoundException("This organisation does not exist.");
    }

    private static OrganisationView toView(Organisation organisation) {
        return new OrganisationView(
                organisation.getId(),
                organisation.getMarket(),
                organisation.getType(),
                organisation.getName(),
                organisation.getCreatedAt());
    }
}
