package com.poshanai.partner;

import com.poshanai.identity.AccountView;
import com.poshanai.partner.internal.OrganisationMembership;
import com.poshanai.partner.internal.OrganisationMembershipRepository;
import com.poshanai.partner.internal.OrganisationMembershipStatus;
import com.poshanai.platform.BusinessRuleViolationException;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Who may do what in a delivery company. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CourierAccessService {

    private final OrganisationMembershipRepository organisationMembershipRepository;
    private final OrganisationAccessService organisationAccessService;

    @Transactional(readOnly = true)
    public CourierAccess requireAccess(AccountView caller, UUID organisationId) {
        MyOrganisationView organisation = organisationAccessService.requireMember(caller, organisationId);
        if (organisation.type() != OrganisationType.DELIVERY) {
            throw new BusinessRuleViolationException("Only a delivery partner has deliveries.");
        }
        return membership(organisationId, caller.id())
                .map(member -> new CourierAccess(organisationId, member.isOwner() || member.isMayAcceptWork()))
                .orElseThrow(() -> organisationAccessService.refused(caller, "organisation", organisationId));
    }

    @Transactional(readOnly = true)
    public boolean isMember(UUID organisationId, UUID userId) {
        return membership(organisationId, userId).isPresent();
    }

    private Optional<OrganisationMembership> membership(UUID organisationId, UUID userId) {
        return organisationMembershipRepository.findByOrganisationIdAndUserIdAndStatus(
                organisationId, userId, OrganisationMembershipStatus.ACTIVE);
    }
}
