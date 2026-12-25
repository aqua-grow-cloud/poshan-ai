package com.poshanai.payment.internal;

import com.poshanai.payment.StatementStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface StatementRepository extends Repository<Statement, UUID> {

    Statement save(Statement statement);

    Optional<Statement> findById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Statement s where s.id = :id")
    Optional<Statement> findByIdForUpdate(@Param("id") UUID id);

    List<Statement> findByOrganisationIdOrderByMonthDesc(UUID organisationId);

    List<Statement> findByStatusNotOrderByMonthAscCreatedAtAsc(StatementStatus status);
}
