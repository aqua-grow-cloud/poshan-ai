package com.poshanai.fulfilment.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface BatchMealRepository extends Repository<BatchMeal, UUID> {

    BatchMeal save(BatchMeal meal);

    /** Writes at once: a portion must have left one batch before it enters another. */
    void flush();

    List<BatchMeal> findByBatchIdInAndActiveTrueOrderByCustomerMealId(Collection<UUID> batchIds);

    List<BatchMeal> findByCustomerMealIdInAndActiveTrue(Collection<UUID> customerMealIds);

    /** Pairs of a portion and a kitchen that was asked for it before. */
    @Query("select m.customerMealId, b.kitchenId from BatchMeal m, Batch b where b.id = m.batchId"
            + " and m.customerMealId in :ids and m.active = false and b.askedAt is not null")
    List<Object[]> findAsked(@Param("ids") Collection<UUID> customerMealIds);
}
