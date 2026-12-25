package com.poshanai.partner;

import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Who may do what with an organisation, in one place. A person can work for several organisations, so the id comes
 * from the request; it counts only after {@link #requireMember} has matched it with the caller's own membership.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class OrganisationAccessService {

    private final OrganisationService organisationService;
    private final AuditService auditService;

    public void requireOperator(AccountView caller) {
        if (!caller.operator()) {
            throw new OperationNotAllowedException("Only the platform operator can do this.");
        }
    }

    /** Somebody else's organisation and one that does not exist give the same 404. */
    public MyOrganisationView requireMember(AccountView caller, UUID organisationId) {
        return organisationService.organisationsOf(caller.id()).stream()
                .filter(organisation -> organisation.id().equals(organisationId))
                .findFirst()
                .orElseThrow(() -> refused(caller, "organisation", organisationId));
    }

    /** Staff of the organisation know that it exists, so they get a plain refusal. */
    public MyOrganisationView requireOwner(AccountView caller, UUID organisationId) {
        MyOrganisationView organisation = requireMember(caller, organisationId);
        if (organisation.role() != OrganisationRole.OWNER) {
            throw new OperationNotAllowedException("Only an owner of the organisation can do this.");
        }
        return organisation;
    }

    /** Whoever works for a partner decides nothing about it. */
    public boolean worksFor(UUID userId, UUID organisationId) {
        return organisationService.organisationsOf(userId).stream()
                .anyMatch(organisation -> organisation.id().equals(organisationId));
    }

    /** Notes the attempt and answers as if the thing did not exist. */
    public ResourceNotFoundException refused(AccountView caller, String targetType, UUID targetId) {
        auditService.recordRefusal(caller.id(), targetType, targetId);
        return new ResourceNotFoundException("This " + targetType + " does not exist.");
    }
}
