package com.poshanai.partner.internal;

import com.poshanai.partner.InvitationState;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface OrganisationInvitationRepository extends Repository<OrganisationInvitation, UUID> {

    OrganisationInvitation save(OrganisationInvitation invitation);

    Optional<OrganisationInvitation> findById(UUID id);

    Optional<OrganisationInvitation> findByIdAndOrganisationId(UUID id, UUID organisationId);

    Optional<OrganisationInvitation> findByTokenHash(String tokenHash);

    List<OrganisationInvitation> findByOrganisationIdAndStatusOrderByCreatedAt(
            UUID organisationId, InvitationState status);
}
