package com.poshanai.payment.internal;

import com.poshanai.payment.EarningKind;
import com.poshanai.payment.EarningStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EarningRepository extends Repository<Earning, UUID> {

    Earning save(Earning earning);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Earning e where e.id = :id")
    Optional<Earning> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByOrganisationIdAndKindAndWorkId(UUID organisationId, EarningKind kind, UUID workId);

    List<Earning> findByOrganisationIdAndDayBetweenOrderByDayAscCreatedAtAsc(
            UUID organisationId, LocalDate from, LocalDate to);

    List<Earning> findByStatementIdOrderByDayAscCreatedAtAsc(UUID statementId);

    List<Earning> findByStatusOrderByDay(EarningStatus status);

    /** Not on a statement yet, up to this day. Older lines whose dispute has been settled come along. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Earning e where e.organisationId = :organisationId and e.statementId is null"
            + " and e.status = com.poshanai.payment.EarningStatus.OPEN and e.day <= :until order by e.id")
    List<Earning> findDue(@Param("organisationId") UUID organisationId, @Param("until") LocalDate until);

    @Query("select distinct e.organisationId from Earning e where e.statementId is null"
            + " and e.status = com.poshanai.payment.EarningStatus.OPEN and e.day <= :until")
    List<UUID> findOrganisationsDue(@Param("until") LocalDate until);
}
