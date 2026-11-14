package com.poshanai.mealplanning.internal;

import com.poshanai.platform.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One person's plan for one week. Created by an insert-if-absent in the repository, never by a constructor, and
 * never edited: its entries change, not the plan.
 */
@Entity
@Table(schema = "mealplanning", name = "meal_plan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MealPlan extends AssignedIdEntity {

    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(name = "family_group_id", nullable = false, updatable = false)
    private UUID familyGroupId;

    @Column(name = "week_start", nullable = false, updatable = false)
    private LocalDate weekStart;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
