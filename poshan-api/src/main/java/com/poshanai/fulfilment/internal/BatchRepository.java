package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface BatchRepository extends Repository<Batch, UUID> {

    Batch save(Batch batch);

    Optional<Batch> findById(UUID id);

    List<Batch> findByIdIn(Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Batch b where b.id in :ids order by b.id")
    List<Batch> findAllForUpdate(@Param("ids") Collection<UUID> ids);

    List<Batch> findByAreaIdAndWeekOrderByServiceDateAscNameAsc(UUID areaId, LocalDate week);

    @Query("select b from Batch b where b.kitchenId = :kitchenId and b.productionDate between :from and :to"
            + " and b.status in :statuses order by b.productionDate, b.name, b.id")
    List<Batch> findWork(
            @Param("kitchenId") UUID kitchenId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("statuses") Collection<BatchStatus> statuses);

    List<Batch> findByStatusIn(Collection<BatchStatus> statuses);

    List<Batch> findByHeldBy(UUID caseId);

    /** Category and sum of portions on one production day. */
    @Query("select b.category, sum(b.portions) from Batch b where b.kitchenId = :kitchenId"
            + " and b.productionDate = :day and b.status in :statuses group by b.category")
    List<Object[]> sumPortions(
            @Param("kitchenId") UUID kitchenId,
            @Param("day") LocalDate day,
            @Param("statuses") Collection<BatchStatus> statuses);

    /** Production days from today on for which this kitchen has work. */
    @Query("select distinct b.productionDate from Batch b where b.kitchenId = :kitchenId and b.productionDate >= :from"
            + " and b.status in :statuses")
    List<LocalDate> findDays(
            @Param("kitchenId") UUID kitchenId,
            @Param("from") LocalDate from,
            @Param("statuses") Collection<BatchStatus> statuses);
}
