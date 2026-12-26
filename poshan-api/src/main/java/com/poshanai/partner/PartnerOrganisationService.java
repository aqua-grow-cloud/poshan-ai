package com.poshanai.partner;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** What a partner sees: the organisations they work for, and nothing of any other. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PartnerOrganisationService {

    private final OrganisationAccessService organisationAccessService;
    private final OrganisationService organisationService;
    private final UserAccountService userAccountService;

    public List<MyOrganisationView> myOrganisations(AccountView caller) {
        return organisationService.organisationsOf(caller.id());
    }

    /** Anybody with a confirmed email can apply; they get work only after the check (see {@link VerificationService}). */
    public OrganisationView apply(AccountView caller, String market, OrganisationType type, String name) {
        userAccountService.requireVerifiedEmail(caller.id());
        return organisationService.create(market, type, name, caller.id(), caller.id());
    }

    public OrganisationDetailView detail(AccountView caller, UUID organisationId) {
        MyOrganisationView organisation = organisationAccessService.requireMember(caller, organisationId);
        return organisationService.detail(organisation.id());
    }
}
