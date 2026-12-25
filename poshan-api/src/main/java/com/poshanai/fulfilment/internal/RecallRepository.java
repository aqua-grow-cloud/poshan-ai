package com.poshanai.fulfilment.internal;

import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface RecallRepository extends Repository<Recall, UUID> {

    Recall save(Recall recall);

    boolean existsByIngredientIdAndLotNoIgnoreCase(UUID ingredientId, String lotNo);
}
