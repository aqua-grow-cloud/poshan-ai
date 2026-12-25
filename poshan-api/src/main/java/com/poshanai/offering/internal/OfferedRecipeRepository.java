package com.poshanai.offering.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface OfferedRecipeRepository extends Repository<OfferedRecipe, UUID> {

    OfferedRecipe save(OfferedRecipe recipe);

    Optional<OfferedRecipe> findById(UUID id);

    /** Serialises making and publishing versions of one recipe. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OfferedRecipe r where r.id = :id")
    Optional<OfferedRecipe> findByIdForUpdate(@Param("id") UUID id);
}
