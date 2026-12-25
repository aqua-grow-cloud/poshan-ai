package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.CaseKind;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Something that threatens confirmed meals. It stays open until every one of them has an outcome. */
@Entity
@Table(schema = "fulfilment", name = "work_case")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkCase extends AssignedIdEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CaseKind kind;

    /** What the case is about; there is only one open case about it at a time. */
    @Column(name = "case_key", nullable = false, updatable = false)
    private String caseKey;

    @Column(name = "area_id", nullable = false, updatable = false)
    private UUID areaId;

    @Column(nullable = false, updatable = false)
    private LocalDate week;

    @Column(name = "kitchen_id", updatable = false)
    private UUID kitchenId;

    @Column(nullable = false)
    private boolean critical;

    @Column(nullable = false)
    private String cause;

    @Column(nullable = false)
    private Instant deadline;

    @Column(name = "replace_id")
    private UUID replaceId;

    @Column(name = "substitute_id")
    private UUID substituteId;

    private byte[] photo;

    @Column(name = "photo_type")
    private String photoType;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "escalated_at")
    private Instant escalatedAt;

    private String outcome;

    @Column(name = "close_reason")
    private String closeReason;

    @Column(name = "closed_by")
    private UUID closedBy;

    @Column(name = "closed_at")
    private Instant closedAt;

    @ElementCollection
    @CollectionTable(schema = "fulfilment", name = "work_case_meal", joinColumns = @JoinColumn(name = "case_id"))
    @Column(name = "customer_meal_id", nullable = false)
    private Set<UUID> customerMealIds = new HashSet<>();

    @Version
    private Long version;

    public WorkCase(NewCase input, Instant now) {
        super(Ids.newId());
        this.kind = input.kind();
        this.caseKey = input.key();
        this.areaId = input.areaId();
        this.week = input.week();
        this.kitchenId = input.kitchenId();
        this.openedAt = now;
        update(input);
    }

    public void update(NewCase input) {
        this.critical |= input.critical();
        this.cause = input.cause();
        this.deadline = input.deadline();
        this.customerMealIds.addAll(input.customerMealIds());
    }

    public void propose(UUID replaceId, UUID substituteId) {
        this.replaceId = replaceId;
        this.substituteId = substituteId;
    }

    public void attach(String photoType, byte[] photo) {
        this.photoType = photoType;
        this.photo = photo;
    }

    public void take(UUID userId) {
        requireOpen();
        this.ownerId = userId;
    }

    public void escalated(Instant now) {
        this.escalatedAt = now;
    }

    /** @param by null when the system found every meal settled */
    public void close(String outcome, String reason, UUID by, Instant now) {
        requireOpen();
        this.outcome = outcome;
        this.closeReason = reason;
        this.closedBy = by;
        this.closedAt = now;
    }

    public void requireOpen() {
        if (closedAt != null) {
            throw new BusinessRuleViolationException("This case is already closed.");
        }
    }
}
