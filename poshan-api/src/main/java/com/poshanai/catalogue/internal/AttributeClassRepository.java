package com.poshanai.catalogue.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AttributeClassRepository extends Repository<AttributeClass, UUID> {

    AttributeClass save(AttributeClass attributeClass);

    void delete(AttributeClass attributeClass);

    Optional<AttributeClass> findById(UUID id);

    /** All classes: the pilot has a handful, so they are always read whole. */
    List<AttributeClass> findAllByOrderByNameAsc();
}
