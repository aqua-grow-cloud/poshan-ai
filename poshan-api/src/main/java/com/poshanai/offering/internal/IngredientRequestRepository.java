package com.poshanai.offering.internal;

import com.poshanai.offering.RequestStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface IngredientRequestRepository extends Repository<IngredientRequest, UUID> {

    IngredientRequest save(IngredientRequest request);

    Optional<IngredientRequest> findById(UUID id);

    List<IngredientRequest> findByOrganisationIdOrderByCreatedAtDesc(UUID organisationId);

    List<IngredientRequest> findByStatusOrderByCreatedAt(RequestStatus status);
}
