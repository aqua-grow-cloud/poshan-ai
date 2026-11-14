package com.poshanai.mealplanning.internal;

import com.poshanai.mealplanning.MealSlot;
import com.poshanai.platform.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A recipe in a slot on a day of a plan. Written by an atomic upsert in the repository; read here. */
@Entity
@Table(schema = "mealplanning", name = "meal_plan_entry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MealPlanEntry extends AssignedIdEntity {

    @Column(name = "meal_plan_id", nullable = false, updatable = false)
    private UUID mealPlanId;

    @Column(name = "plan_date", nullable = false, updatable = false)
    private LocalDate planDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MealSlot slot;

    @Column(name = "recipe_id", nullable = false)
    private UUID recipeId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
