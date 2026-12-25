package com.poshanai.fulfilment.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface WorkCaseRepository extends Repository<WorkCase, UUID> {

    WorkCase save(WorkCase workCase);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from WorkCase c where c.id = :id")
    Optional<WorkCase> findByIdForUpdate(@Param("id") UUID id);

    Optional<WorkCase> findById(UUID id);

    Optional<WorkCase> findByCaseKeyAndClosedAtIsNull(String caseKey);

    List<WorkCase> findByClosedAtIsNullOrderByDeadline();
}
