package com.poshanai.catalogue.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AttributeRepository extends Repository<Attribute, UUID> {

    Attribute save(Attribute attribute);

    void delete(Attribute attribute);

    Optional<Attribute> findById(UUID id);

    List<Attribute> findAllByOrderByPositionAsc();

    List<Attribute> findAllByIdIn(Collection<UUID> ids);

    boolean existsByClassId(UUID classId);

    int countByClassId(UUID classId);
}
