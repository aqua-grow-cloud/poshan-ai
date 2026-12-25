package com.poshanai.payment.internal;

import com.poshanai.payment.EarningKind;
import com.poshanai.payment.EarningStatus;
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

/** What a partner gets for one finished piece of work, at the rate that was fixed when it was accepted. */
@Entity
@Table(schema = "payment", name = "earning")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Earning extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private EarningKind kind;

    @Column(name = "work_id", nullable = false, updatable = false)
    private UUID workId;

    @Column(nullable = false, updatable = false)
    private LocalDate day;

    @Column(nullable = false, updatable = false)
    private String description;

    @Column(name = "amount_cents", nullable = false)
    private int amountCents;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EarningStatus status;

    private String dispute;

    private String answer;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "statement_id")
    private UUID statementId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    public Earning(
            UUID organisationId,
            EarningKind kind,
            UUID workId,
            LocalDate day,
            String description,
            int amountCents,
            Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.kind = kind;
        this.workId = workId;
        this.day = day;
        this.description = description;
        this.amountCents = amountCents;
        this.status = EarningStatus.OPEN;
        this.createdAt = now;
    }

    public void putOn(UUID statementId) {
        this.statementId = statementId;
    }

    /** Leaves its statement, so that everything else on it can be paid. */
    public void disputed(String note) {
        if (status == EarningStatus.DISPUTED) {
            throw new BusinessRuleViolationException("You have already told us about this line.");
        }
        this.status = EarningStatus.DISPUTED;
        this.dispute = note;
        this.statementId = null;
    }

    /** It goes on the next statement with this amount. */
    public void decide(int amountCents, String answer, UUID by) {
        if (status != EarningStatus.DISPUTED) {
            throw new BusinessRuleViolationException("Nobody disputes this line.");
        }
        this.status = EarningStatus.OPEN;
        this.amountCents = amountCents;
        this.answer = answer;
        this.decidedBy = by;
    }
}
