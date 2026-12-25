package com.poshanai.partner.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface KitchenRepository extends Repository<Kitchen, UUID> {

    Kitchen save(Kitchen kitchen);

    Optional<Kitchen> findById(UUID id);

    List<Kitchen> findByOrganisationIdOrderByName(UUID organisationId);

    List<Kitchen> findByAreaIdOrderByName(UUID areaId);

    List<Kitchen> findByIdIn(Collection<UUID> ids);
}
