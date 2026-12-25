package com.poshanai.payment.internal;

import com.poshanai.payment.StatementStatus;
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
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What a partner is paid for one month. */
@Entity
@Table(schema = "payment", name = "statement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Statement extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    /** The first day of the month. */
    @Column(nullable = false, updatable = false)
    private LocalDate month;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatementStatus status;

    @Column(name = "total_cents", nullable = false)
    private int totalCents;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "paid_by")
    private UUID paidBy;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Column(name = "bank_reference")
    private String bankReference;

    @Version
    private Long version;

    public Statement(UUID organisationId, LocalDate month, int totalCents, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.month = month;
        this.totalCents = totalCents;
        this.status = StatementStatus.DRAFT;
        this.createdAt = now;
    }

    /** Only while nobody has approved it. */
    public void takeOff(int amountCents) {
        require(StatementStatus.DRAFT, "This line is on a statement that has already been approved.");
        this.totalCents -= amountCents;
    }

    public void approve(UUID by, Instant now) {
        require(StatementStatus.DRAFT, "This statement has already been approved.");
        this.status = StatementStatus.APPROVED;
        this.approvedBy = by;
        this.approvedAt = now;
    }

    public void paid(UUID by, LocalDate on, String bankReference) {
        require(StatementStatus.APPROVED, "Only an approved statement that is not paid yet can be paid.");
        this.status = StatementStatus.PAID;
        this.paidBy = by;
        this.paidOn = on;
        this.bankReference = bankReference;
    }

    private void require(StatementStatus expected, String otherwise) {
        if (status != expected) {
            throw new BusinessRuleViolationException(otherwise);
        }
    }
}
