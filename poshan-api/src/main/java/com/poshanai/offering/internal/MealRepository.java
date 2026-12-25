package com.poshanai.offering.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface MealRepository extends Repository<Meal, UUID> {

    Meal save(Meal meal);

    Optional<Meal> findById(UUID id);

    List<Meal> findAllByOrderByCreatedAt();

    List<Meal> findByActiveTrueOrderByCreatedAt();

    List<Meal> findByRecipeId(UUID recipeId);

    List<Meal> findByIdIn(Collection<UUID> ids);
}
