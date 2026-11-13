package com.poshanai.family;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.family.internal.FamilyGroupRepository;
import com.poshanai.family.internal.FamilyMembership;
import com.poshanai.family.internal.FamilyMembershipRepository;
import com.poshanai.family.internal.MembershipStatus;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Who belongs to a family. Every method on a family takes the family id; nothing here trusts a request. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MembershipService {

    private final FamilyMembershipRepository familyMembershipRepository;
    private final FamilyGroupRepository familyGroupRepository;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final Clock clock;

    /** The family a person belongs to, if any. This is how a caller's tenant is resolved. */
    @Transactional(readOnly = true)
    public Optional<MyFamilyView> findFamilyOf(UUID userId) {
        return familyMembershipRepository
                .findByUserIdAndStatus(userId, MembershipStatus.ACTIVE)
                .flatMap(membership -> familyGroupRepository
                        .findById(membership.getFamilyGroupId())
                        .map(family -> new MyFamilyView(family.getId(), family.getName(), membership.getRole())));
    }

    @Transactional(readOnly = true)
    public List<MemberView> members(UUID familyGroupId) {
        List<FamilyMembership> memberships = familyMembershipRepository.findByFamilyGroupIdAndStatusOrderByJoinedAt(
                familyGroupId, MembershipStatus.ACTIVE);
        Map<UUID, String> names = userAccountService.displayNames(
                memberships.stream().map(FamilyMembership::getUserId).toList());
        return memberships.stream()
                .map(membership -> new MemberView(
                        membership.getUserId(),
                        names.getOrDefault(membership.getUserId(), ""),
                        membership.getRole(),
                        membership.getJoinedAt()))
                .toList();
    }

    /** A family always keeps at least one admin. The family row is locked so two admins cannot remove each other. */
    @Transactional
    public void remove(UUID familyGroupId, UUID userId, UUID actorUserId) {
        familyGroupRepository
                .findByIdForUpdate(familyGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("This family does not exist."));
        FamilyMembership membership = familyMembershipRepository
                .findByFamilyGroupIdAndUserIdAndStatus(familyGroupId, userId, MembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("This person is not in the family."));
        if (membership.isAdmin()
                && familyMembershipRepository.countByFamilyGroupIdAndRoleAndStatus(
                                familyGroupId, FamilyRole.FAMILY_ADMIN, MembershipStatus.ACTIVE)
                        <= 1) {
            throw new BusinessRuleViolationException("A family needs at least one admin.");
        }
        membership.remove(clock.instant());
        auditService.record(
                AuditAction.MEMBER_REMOVED,
                actorUserId,
                familyGroupId,
                "family_membership",
                membership.getId(),
                Map.of());
    }
}
