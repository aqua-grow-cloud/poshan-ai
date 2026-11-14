package com.poshanai.mealplanning.internal;

import com.poshanai.mealplanning.GenerationOutcome;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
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

/** One AI planning request. Insert-only: no prompt, preferences, recipe or answer is kept, only how it went. */
@Entity
@Table(schema = "mealplanning", name = "generation_run")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GenerationRun extends AssignedIdEntity {

    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(name = "family_group_id", nullable = false, updatable = false)
    private UUID familyGroupId;

    @Column(name = "week_start", nullable = false, updatable = false)
    private LocalDate weekStart;

    @Column(nullable = false, updatable = false)
    private String provider;

    @Column(nullable = false, updatable = false)
    private String model;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private GenerationOutcome outcome;

    @Column(name = "rejection_reason", updatable = false)
    private String rejectionReason;

    @Column(name = "duration_ms", nullable = false, updatable = false)
    private int durationMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private GenerationRun(
            UUID ownerUserId,
            UUID familyGroupId,
            LocalDate weekStart,
            String provider,
            String model,
            GenerationOutcome outcome,
            String rejectionReason,
            int durationMs,
            Instant now) {
        super(Ids.newId());
        this.ownerUserId = ownerUserId;
        this.familyGroupId = familyGroupId;
        this.weekStart = weekStart;
        this.provider = provider;
        this.model = model;
        this.outcome = outcome;
        this.rejectionReason = rejectionReason;
        this.durationMs = durationMs;
        this.createdAt = now;
    }

    public static GenerationRun finished(
            UUID ownerUserId,
            UUID familyGroupId,
            LocalDate weekStart,
            String provider,
            String model,
            GenerationOutcome outcome,
            String rejectionReason,
            long durationMs,
            Instant now) {
        return new GenerationRun(
                ownerUserId,
                familyGroupId,
                weekStart,
                provider,
                model,
                outcome,
                rejectionReason,
                (int) Math.min(durationMs, Integer.MAX_VALUE),
                now);
    }
}
