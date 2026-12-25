package com.poshanai.partner.internal;

import com.poshanai.partner.VerificationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface VerificationRepository extends Repository<Verification, UUID> {

    Verification save(Verification verification);

    Optional<Verification> findById(UUID id);

    List<Verification> findByOrganisationId(UUID organisationId);

    Optional<Verification> findByOrganisationIdAndKitchenIdIsNull(UUID organisationId);

    Optional<Verification> findByKitchenId(UUID kitchenId);

    List<Verification> findByStatusOrderBySubmittedAt(VerificationStatus status);
}
