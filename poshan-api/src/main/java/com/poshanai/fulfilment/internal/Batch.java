package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BatchStatus;
import com.poshanai.offering.MealCategory;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One meal cooked by one kitchen for one service day (the "preparation assignment" of the requirements). */
@Entity
@Table(schema = "fulfilment", name = "batch")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Batch extends AssignedIdEntity {

    @Column(name = "area_id", nullable = false, updatable = false)
    private UUID areaId;

    @Column(name = "kitchen_id", nullable = false, updatable = false)
    private UUID kitchenId;

    @Column(nullable = false, updatable = false)
    private LocalDate week;

    @Column(name = "service_date", nullable = false, updatable = false)
    private LocalDate serviceDate;

    @Column(name = "production_date", nullable = false, updatable = false)
    private LocalDate productionDate;

    @Column(name = "meal_id", nullable = false, updatable = false)
    private UUID mealId;

    @Column(name = "recipe_id", nullable = false, updatable = false)
    private UUID recipeId;

    @Column(name = "recipe_version_id", nullable = false, updatable = false)
    private UUID recipeVersionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MealCategory category;

    @Column(nullable = false, updatable = false)
    private String name;

    @Column(nullable = false)
    private int portions;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BatchStatus status;

    /** Why this kitchen was chosen. */
    @Column(nullable = false, updatable = false)
    private String why;

    /** Why it was rejected, cancelled or failed. */
    private String reason;

    @Column(name = "asked_at")
    private Instant askedAt;

    @Column(name = "respond_by")
    private Instant respondBy;

    @Column(name = "decided_by")
    private UUID decidedBy;

    /** Per portion, fixed when the kitchen accepts. */
    @Column(name = "pay_cents")
    private Integer payCents;

    /** The open case that keeps this batch from going on. */
    @Column(name = "held_by")
    private UUID heldBy;

    /** Something changed after the kitchen accepted, and it has not confirmed that it saw it. */
    @Column(name = "change_note")
    private String changeNote;

    @Column(name = "replaced_id")
    private UUID replacedId;

    @Column(name = "substitute_id")
    private UUID substituteId;

    @Column(name = "core_celsius")
    private BigDecimal coreCelsius;

    @Column(name = "chilled_celsius")
    private BigDecimal chilledCelsius;

    @Column(name = "measured_by")
    private UUID measuredBy;

    @Column(name = "measured_at")
    private Instant measuredAt;

    @Version
    private Long version;

    public Batch(UUID areaId, UUID kitchenId, ConfirmedMeal meal, int portions, String why) {
        super(Ids.newId());
        this.areaId = areaId;
        this.kitchenId = kitchenId;
        this.week = meal.week();
        this.serviceDate = meal.serviceDate();
        this.productionDate = FulfilmentClock.productionDate(meal.serviceDate());
        this.mealId = meal.mealId();
        this.recipeId = meal.recipeId();
        this.recipeVersionId = meal.recipeVersionId();
        this.category = meal.category();
        this.name = meal.name();
        this.portions = portions;
        this.status = BatchStatus.PLANNED;
        this.why = why;
    }

    /** A part of this batch that goes its own way from now on. */
    public Batch split(int portions) {
        Batch part = new Batch();
        part.copyFrom(this);
        part.portions = portions;
        this.portions -= portions;
        return part;
    }

    public void propose(Instant now, Instant respondBy) {
        require(BatchStatus.PLANNED);
        this.status = BatchStatus.PROPOSED;
        this.askedAt = now;
        this.respondBy = respondBy;
    }

    public void requireAnswerable(Instant now) {
        if (status != BatchStatus.PROPOSED || !now.isBefore(respondBy)) {
            throw new BusinessRuleViolationException("This proposal can no longer be answered. It is "
                    + (status == BatchStatus.PROPOSED ? BatchStatus.EXPIRED : status) + ".");
        }
    }

    public void accept(UUID by, int payCents) {
        require(BatchStatus.PROPOSED);
        this.status = BatchStatus.ACCEPTED;
        this.decidedBy = by;
        this.payCents = payCents;
    }

    /** Ends this batch without food; its portions need somebody else, or nobody. */
    public void end(BatchStatus target, String reason, UUID by) {
        this.status = target;
        this.reason = reason;
        this.decidedBy = by == null ? decidedBy : by;
        this.heldBy = null;
        this.changeNote = null;
    }

    public void start() {
        require(BatchStatus.ACCEPTED);
        this.status = BatchStatus.IN_PREPARATION;
    }

    public void measured(BigDecimal core, BigDecimal chilled, UUID by, Instant now) {
        require(BatchStatus.IN_PREPARATION);
        this.coreCelsius = core;
        this.chilledCelsius = chilled;
        this.measuredBy = by;
        this.measuredAt = now;
    }

    public void prepared() {
        require(BatchStatus.IN_PREPARATION);
        this.status = BatchStatus.PREPARED;
    }

    public void packed() {
        require(BatchStatus.PREPARED);
        this.status = BatchStatus.PACKED;
    }

    public void handedOver() {
        require(BatchStatus.PACKED);
        this.status = BatchStatus.HANDED_OVER;
    }

    public void losePortions(int lost, String note) {
        this.portions -= lost;
        if (BatchStatus.IN_KITCHEN.contains(status)) {
            this.changeNote = note;
        }
    }

    public void hold(UUID caseId) {
        this.heldBy = caseId;
    }

    public void release() {
        this.heldBy = null;
    }

    public void substitute(UUID replacedId, UUID substituteId) {
        this.replacedId = replacedId;
        this.substituteId = substituteId;
        this.changeNote = "The operator approved another ingredient.";
    }

    public void acknowledge() {
        this.changeNote = null;
    }

    /** Before anything goes on: nothing is being clarified, and staff know the latest change. */
    public void requireFree() {
        if (heldBy != null) {
            throw new BusinessRuleViolationException("An operator is looking into this work. Please wait.");
        }
        if (changeNote != null) {
            throw new BusinessRuleViolationException("Please confirm the change first: " + changeNote);
        }
    }

    private void require(BatchStatus expected) {
        if (status != expected) {
            throw new BusinessRuleViolationException("This work is " + status + ", not " + expected + ".");
        }
    }

    private void copyFrom(Batch other) {
        assignId(Ids.newId());
        this.areaId = other.areaId;
        this.kitchenId = other.kitchenId;
        this.week = other.week;
        this.serviceDate = other.serviceDate;
        this.productionDate = other.productionDate;
        this.mealId = other.mealId;
        this.recipeId = other.recipeId;
        this.recipeVersionId = other.recipeVersionId;
        this.category = other.category;
        this.name = other.name;
        this.status = other.status;
        this.why = other.why;
        this.askedAt = other.askedAt;
        this.respondBy = other.respondBy;
        this.decidedBy = other.decidedBy;
        this.payCents = other.payCents;
        this.changeNote = other.changeNote;
        this.replacedId = other.replacedId;
        this.substituteId = other.substituteId;
        this.coreCelsius = other.coreCelsius;
        this.chilledCelsius = other.chilledCelsius;
        this.measuredBy = other.measuredBy;
        this.measuredAt = other.measuredAt;
    }
}
