package com.poshanai.mealplanning.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Every method takes the owner and the family, so a plan can only be reached by the person it belongs to. */
public interface MealPlanRepository extends Repository<MealPlan, UUID> {

    Optional<MealPlan> findByOwnerUserIdAndFamilyGroupIdAndWeekStart(
            UUID ownerUserId, UUID familyGroupId, LocalDate weekStart);

    /**
     * Creates the person's plan for the week unless it exists. Native SQL because only an atomic
     * insert-if-absent keeps two simultaneous first edits from colliding on the unique key (and, inside one
     * transaction, a failed insert would poison it).
     */
    @Modifying
    @Query(value = """
                    INSERT INTO mealplanning.meal_plan (id, owner_user_id, family_group_id, week_start, created_at)
                    VALUES (:id, :ownerUserId, :familyGroupId, :weekStart, :now)
                    ON CONFLICT (owner_user_id, week_start) DO NOTHING
                    """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("ownerUserId") UUID ownerUserId,
            @Param("familyGroupId") UUID familyGroupId,
            @Param("weekStart") LocalDate weekStart,
            @Param("now") Instant now);
}
