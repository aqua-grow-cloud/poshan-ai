package com.poshanai.family.internal;

import com.poshanai.family.FamilyRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface FamilyMembershipRepository extends Repository<FamilyMembership, UUID> {

    FamilyMembership save(FamilyMembership membership);

    /**
     * The one place a tenant is resolved: from the caller's own user id (taken from the security context),
     * never from the request. Everything else takes the family id this returns.
     */
    Optional<FamilyMembership> findByUserIdAndStatus(UUID userId, MembershipStatus status);

    List<FamilyMembership> findByFamilyGroupIdAndStatusOrderByJoinedAt(UUID familyGroupId, MembershipStatus status);

    Optional<FamilyMembership> findByFamilyGroupIdAndUserIdAndStatus(
            UUID familyGroupId, UUID userId, MembershipStatus status);

    long countByFamilyGroupIdAndRoleAndStatus(UUID familyGroupId, FamilyRole role, MembershipStatus status);
}
