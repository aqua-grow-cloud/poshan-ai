package com.poshanai.fulfilment.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface BatchLotRepository extends Repository<BatchLot, UUID> {

    BatchLot save(BatchLot lot);

    List<BatchLot> findByBatchIdInOrderByRecordedAt(Collection<UUID> batchIds);

    List<BatchLot> findByIngredientIdAndLotNoIgnoreCase(UUID ingredientId, String lotNo);
}
