package com.poshanai.catalogue.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface CompositionSourceRepository extends Repository<CompositionSource, UUID> {

    CompositionSource save(CompositionSource compositionSource);

    Optional<CompositionSource> findByNameAndVersion(String name, String version);

    List<CompositionSource> findAllByIdIn(Collection<UUID> ids);

    Optional<CompositionSource> findById(UUID id);
}
