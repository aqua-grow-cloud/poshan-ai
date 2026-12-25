package com.poshanai.partner;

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
                .orElseThrow(() -> new ResourceNotFoundException("This organisation does not exist."));
    }
}
