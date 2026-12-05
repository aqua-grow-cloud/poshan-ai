package com.poshanai.mealplanning.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface MealPlanEntryRepository extends Repository<MealPlanEntry, UUID> {

    List<MealPlanEntry> findAllByMealPlanIdOrderByPlanDateAscSlotAsc(UUID mealPlanId);

    /** The recipes this person planned in a stretch of days (a family is the tenant, the owner the person). */
    @Query("select e.recipeId from MealPlanEntry e, MealPlan p where e.mealPlanId = p.id"
            + " and p.ownerUserId = :ownerUserId and p.familyGroupId = :familyGroupId"
            + " and e.planDate between :from and :to")
    List<UUID> findRecipeIdsPlanned(
            @Param("ownerUserId") UUID ownerUserId,
            @Param("familyGroupId") UUID familyGroupId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    /** The slots this person has filled on one day. */
    @Query("select e.slot from MealPlanEntry e, MealPlan p where e.mealPlanId = p.id"
            + " and p.ownerUserId = :ownerUserId and p.familyGroupId = :familyGroupId and e.planDate = :planDate")
    List<com.poshanai.mealplanning.MealSlot> findFilledSlots(
            @Param("ownerUserId") UUID ownerUserId,
            @Param("familyGroupId") UUID familyGroupId,
            @Param("planDate") LocalDate planDate);

    /**
     * Puts the recipe in the slot, replacing what was there. Native SQL because the atomic upsert is what keeps two
     * simultaneous edits of one slot from colliding on the unique key.
     */
    @Modifying
    @Query(value = """
                    INSERT INTO mealplanning.meal_plan_entry (id, meal_plan_id, plan_date, slot, recipe_id, created_at)
                    VALUES (:id, :mealPlanId, :planDate, :slot, :recipeId, :now)
                    ON CONFLICT (meal_plan_id, plan_date, slot) DO UPDATE SET recipe_id = EXCLUDED.recipe_id
                    """, nativeQuery = true)
    int upsert(
            @Param("id") UUID id,
            @Param("mealPlanId") UUID mealPlanId,
            @Param("planDate") LocalDate planDate,
            @Param("slot") String slot,
            @Param("recipeId") UUID recipeId,
            @Param("now") Instant now);

    @Modifying
    @Query("delete from MealPlanEntry e where e.mealPlanId = :mealPlanId and e.planDate = :planDate and e.slot = :slot")
    int remove(
            @Param("mealPlanId") UUID mealPlanId,
            @Param("planDate") LocalDate planDate,
            @Param("slot") com.poshanai.mealplanning.MealSlot slot);

    /** Takes a recipe out of every plan of one person, for when they delete their own adapted recipe. */
    @Modifying
    @Query("delete from MealPlanEntry e where e.recipeId = :recipeId and e.mealPlanId in"
            + " (select p.id from MealPlan p where p.ownerUserId = :ownerUserId)")
    int removeRecipeFromPlansOf(@Param("ownerUserId") UUID ownerUserId, @Param("recipeId") UUID recipeId);
}
