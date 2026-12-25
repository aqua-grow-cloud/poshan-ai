package com.poshanai.fulfilment.internal;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface KitchenSetupRepository extends Repository<KitchenSetup, UUID> {

    KitchenSetup save(KitchenSetup setup);

    Optional<KitchenSetup> findById(UUID id);

    List<KitchenSetup> findByIdIn(Collection<UUID> ids);

    /** Whoever gives work to a kitchen or changes its capacity holds this lock, always in the same order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from KitchenSetup s where s.id in :ids order by s.id")
    List<KitchenSetup> findAllForUpdate(@Param("ids") Collection<UUID> ids);
}
