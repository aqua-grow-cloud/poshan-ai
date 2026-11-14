package com.poshanai.catalogue.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface IngredientCompositionRepository extends Repository<IngredientComposition, UUID> {

    IngredientComposition save(IngredientComposition ingredientComposition);

    Optional<IngredientComposition> findByIngredientId(UUID ingredientId);

    List<IngredientComposition> findAllByIngredientIdIn(Collection<UUID> ingredientIds);
}
