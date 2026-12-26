package com.poshanai.partner;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.InvalidInputException;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** What the platform operator does with partner organisations. People are named by the email they sign in with. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class OperatorOrganisationService {

    private final OrganisationAccessService organisationAccessService;
    private final StaffAccessService staffAccessService;
    private final OrganisationService organisationService;
    private final UserAccountService userAccountService;

    /** Also for finance staff, who agree the rates of every partner. */
    public List<OrganisationView> list(AccountView caller) {
        if (!staffAccessService.permissionsOf(caller.id()).contains(StaffPermission.FINANCE)) {
            organisationAccessService.requireOperator(caller);
        }
        return organisationService.all();
    }

    public OrganisationDetailView detail(AccountView caller, UUID organisationId) {
        organisationAccessService.requireOperator(caller);
        return organisationService.detail(organisationId);
    }

    public OrganisationView create(
            AccountView caller, String market, OrganisationType type, String name, String ownerEmail) {
        organisationAccessService.requireOperator(caller);
        return organisationService.create(market, type, name, accountOf(ownerEmail), caller.id());
    }

    public void addMember(AccountView caller, UUID organisationId, String email, OrganisationRole role) {
        organisationAccessService.requireOperator(caller);
        organisationService.addMember(organisationId, accountOf(email), role, caller.id());
    }

    public void removeMember(AccountView caller, UUID organisationId, UUID userId) {
        organisationAccessService.requireOperator(caller);
        organisationService.removeMember(organisationId, userId, caller.id());
    }

    private UUID accountOf(String email) {
        return userAccountService
                .findVerifiedByEmail(email)
                .map(AccountView::id)
                .orElseThrow(
                        () -> new InvalidInputException(
                                "No account with this confirmed email exists. The person has to sign up and confirm it first."));
    }
}
