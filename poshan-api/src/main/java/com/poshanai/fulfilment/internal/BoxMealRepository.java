package com.poshanai.fulfilment.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface BoxMealRepository extends Repository<BoxMeal, UUID> {

    BoxMeal save(BoxMeal meal);

    void flush();

    Optional<BoxMeal> findByCode(String code);

    List<BoxMeal> findByBoxIdInAndRemovedFalseOrderByCode(Collection<UUID> boxIds);

    List<BoxMeal> findByCustomerMealIdInAndRemovedFalse(Collection<UUID> customerMealIds);

    /** Also portions that were taken out of their box. */
    List<BoxMeal> findByBatchIdIn(Collection<UUID> batchIds);

    int countByBoxId(UUID boxId);
}
