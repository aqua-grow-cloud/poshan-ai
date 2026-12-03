package com.poshanai.family;

import com.poshanai.identity.AccountView;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * The caller's own family. Any member can see which family they are in; managing members and join links is
 * for the family admin. The family is always the one the caller belongs to.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MyFamilyService {

    private final FamilyAccessService familyAccessService;
    private final MembershipService membershipService;
    private final InvitationService invitationService;
    private final FamilyService familyService;

    public MyFamilyView myFamily(AccountView caller) {
        return familyAccessService.requireMember(caller);
    }

    public List<MemberView> members(AccountView caller) {
        return membershipService.members(
                familyAccessService.requireAdmin(caller).id());
    }

    public void removeMember(AccountView caller, UUID userId) {
        MyFamilyView family = familyAccessService.requireAdmin(caller);
        membershipService.remove(family.id(), userId, caller.id());
    }

    public void changeMemberRole(AccountView caller, UUID userId, FamilyRole role) {
        MyFamilyView family = familyAccessService.requireAdmin(caller);
        membershipService.changeRole(family.id(), userId, role, caller.id());
    }

    public MyFamilyView rename(AccountView caller, String name) {
        MyFamilyView family = familyAccessService.requireAdmin(caller);
        familyService.rename(family.id(), name, caller.id());
        return familyAccessService.requireMember(caller);
    }

    public IssuedInvitation createMemberInvitation(AccountView caller, String label) {
        MyFamilyView family = familyAccessService.requireAdmin(caller);
        return invitationService.issue(family.id(), FamilyRole.FAMILY_MEMBER, label, caller.id());
    }

    public List<InvitationView> invitations(AccountView caller) {
        return invitationService.list(familyAccessService.requireAdmin(caller).id());
    }

    public IssuedInvitation renewInvitation(AccountView caller, UUID invitationId) {
        MyFamilyView family = familyAccessService.requireAdmin(caller);
        return invitationService.renew(family.id(), invitationId, caller.id());
    }

    public void revokeInvitation(AccountView caller, UUID invitationId) {
        MyFamilyView family = familyAccessService.requireAdmin(caller);
        invitationService.revoke(family.id(), invitationId, caller.id());
    }
}
