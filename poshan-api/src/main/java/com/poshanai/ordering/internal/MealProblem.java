package com.poshanai.ordering.internal;

import com.poshanai.ordering.ProblemStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "ordering", name = "meal_problem")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MealProblem extends AssignedIdEntity {

    @Column(name = "customer_meal_id", nullable = false, updatable = false)
    private UUID customerMealId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String description;

    @Column(updatable = false)
    private byte[] photo;

    @Column(name = "photo_type", updatable = false)
    private String photoType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProblemStatus status;

    @Column(name = "refund_percent")
    private Integer refundPercent;

    private String answer;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    public MealProblem(CustomerMeal meal, String description, byte[] photo, String photoType, Instant now) {
        super(Ids.newId());
        this.customerMealId = meal.getId();
        this.userId = meal.getUserId();
        this.description = description;
        this.photo = photo;
        this.photoType = photoType;
        this.status = ProblemStatus.OPEN;
        this.createdAt = now;
    }

    public void decide(int refundPercent, String answer, UUID by) {
        if (status != ProblemStatus.OPEN) {
            throw new BusinessRuleViolationException("This report has already been decided.");
        }
        this.status = ProblemStatus.DECIDED;
        this.refundPercent = refundPercent;
        this.answer = answer;
        this.decidedBy = by;
    }
}
