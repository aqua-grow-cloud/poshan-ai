package com.poshanai.payment.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ChargeRepository extends Repository<Charge, UUID> {

    Charge save(Charge charge);

    Optional<Charge> findById(UUID id);

    Optional<Charge> findByReference(UUID reference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Charge c where c.id = :id")
    Optional<Charge> findByIdForUpdate(@Param("id") UUID id);
}
