package com.poshanai.catalogue.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AttributeOptionRepository extends Repository<AttributeOption, UUID> {

    AttributeOption save(AttributeOption option);

    void delete(AttributeOption option);

    List<AttributeOption> findAllByOrderByPositionAsc();

    List<AttributeOption> findAllByIdIn(Collection<UUID> ids);

    List<AttributeOption> findAllByAttributeIdOrderByPositionAsc(UUID attributeId);
}
