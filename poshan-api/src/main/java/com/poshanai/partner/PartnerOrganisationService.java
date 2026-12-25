package com.poshanai.partner;

import com.poshanai.identity.AccountView;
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

    public List<MyOrganisationView> myOrganisations(AccountView caller) {
        return organisationService.organisationsOf(caller.id());
    }

    public OrganisationDetailView detail(AccountView caller, UUID organisationId) {
        MyOrganisationView organisation = organisationAccessService.requireMember(caller, organisationId);
        return organisationService.detail(organisation.id());
    }
}
