package com.poshanai.partner.internal;

import com.poshanai.partner.OrganisationRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface OrganisationMembershipRepository extends Repository<OrganisationMembership, UUID> {

    OrganisationMembership save(OrganisationMembership membership);

    List<OrganisationMembership> findByOrganisationIdAndStatusOrderByJoinedAt(
            UUID organisationId, OrganisationMembershipStatus status);

    Optional<OrganisationMembership> findByOrganisationIdAndUserIdAndStatus(
            UUID organisationId, UUID userId, OrganisationMembershipStatus status);

    long countByOrganisationIdAndRoleAndStatus(
            UUID organisationId, OrganisationRole role, OrganisationMembershipStatus status);
}
