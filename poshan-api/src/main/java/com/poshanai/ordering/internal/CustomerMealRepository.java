package com.poshanai.ordering.internal;

import com.poshanai.ordering.MealStatus;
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

public interface CustomerMealRepository extends Repository<CustomerMeal, UUID> {

    CustomerMeal save(CustomerMeal meal);

    Optional<CustomerMeal> findById(UUID id);

    List<CustomerMeal> findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(UUID serviceWeekId);

    /** In a fixed order, so that two changes of the same meals wait for each other instead of blocking each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from CustomerMeal m where m.id in :ids order by m.id")
    List<CustomerMeal> findAllForUpdate(@Param("ids") Collection<UUID> ids);

    @Query("select m.id from CustomerMeal m where m.recipeId = :recipeId and m.status not in :finished")
    List<UUID> findIdsOfRecipe(@Param("recipeId") UUID recipeId, @Param("finished") Collection<MealStatus> finished);

    @Query("select m from CustomerMeal m, ServiceWeek w where w.id = m.serviceWeekId and w.areaId = :areaId"
            + " and w.week = :week and w.status = com.poshanai.ordering.WeekStatus.PAID and m.status in :statuses"
            + " order by m.serviceDate, m.category, m.id")
    List<CustomerMeal> findConfirmed(
            @Param("areaId") UUID areaId,
            @Param("week") LocalDate week,
            @Param("statuses") Collection<MealStatus> statuses);

    @Query("select count(m) from CustomerMeal m, ServiceWeek w where w.id = m.serviceWeekId and w.areaId = :areaId"
            + " and m.serviceDate = :day and m.status not in :statuses")
    long countOrdered(
            @Param("areaId") UUID areaId,
            @Param("day") LocalDate day,
            @Param("statuses") Collection<MealStatus> statuses);

    void deleteByServiceWeekId(UUID serviceWeekId);
}
