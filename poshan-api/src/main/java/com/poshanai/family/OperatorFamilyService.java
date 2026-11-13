package com.poshanai.family;

import com.poshanai.identity.AccountView;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the platform operator does with families: create them and hand out the join link of each family's
 * admin. The operator sees names and roles, never a family's private data.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class OperatorFamilyService {

    private final FamilyAccessService familyAccessService;
    private final FamilyService familyService;
    private final MembershipService membershipService;
    private final InvitationService invitationService;

    public FamilyView createFamily(AccountView caller, String name, String description) {
        familyAccessService.requireOperator(caller);
        return familyService.create(caller.id(), name, description);
    }

    public List<FamilySummaryView> listFamilies(AccountView caller) {
        familyAccessService.requireOperator(caller);
        return familyService.summaries();
    }

    @Transactional(readOnly = true)
    public FamilyDetailView familyDetail(AccountView caller, UUID familyGroupId) {
        familyAccessService.requireOperator(caller);
        FamilyView family = familyService.get(familyGroupId);
        return new FamilyDetailView(
                family, membershipService.members(familyGroupId), invitationService.list(familyGroupId));
    }

    public IssuedInvitation createAdminInvitation(AccountView caller, UUID familyGroupId, String label) {
        familyAccessService.requireOperator(caller);
        return invitationService.issue(familyGroupId, FamilyRole.FAMILY_ADMIN, label, caller.id());
    }

    public IssuedInvitation renewInvitation(AccountView caller, UUID familyGroupId, UUID invitationId) {
        familyAccessService.requireOperator(caller);
        return invitationService.renew(familyGroupId, invitationId, caller.id());
    }

    public void revokeInvitation(AccountView caller, UUID familyGroupId, UUID invitationId) {
        familyAccessService.requireOperator(caller);
        invitationService.revoke(familyGroupId, invitationId, caller.id());
    }
}
