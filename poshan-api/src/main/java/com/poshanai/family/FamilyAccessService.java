package com.poshanai.family;

import com.poshanai.identity.AccountView;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Who may do what, in one place: the operator, a family member, a family admin. The family comes from the
 * caller's membership, never from the request.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class FamilyAccessService {

    private final MembershipService membershipService;

    public void requireOperator(AccountView caller) {
        if (!caller.operator()) {
            throw new OperationNotAllowedException("Only the platform operator can do this.");
        }
    }

    /** No family yet: 404, so the web app can say "ask for a join link". */
    public MyFamilyView requireMember(AccountView caller) {
        return membershipService
                .findFamilyOf(caller.id())
                .orElseThrow(() -> new ResourceNotFoundException("You are not part of a family yet."));
    }

    public MyFamilyView requireAdmin(AccountView caller) {
        MyFamilyView family = requireMember(caller);
        if (family.role() != FamilyRole.FAMILY_ADMIN) {
            throw new OperationNotAllowedException("Only a family admin can do this.");
        }
        return family;
    }
}
