package com.poshanai.payment.internal;

import com.poshanai.payment.MoneyLine;
import com.poshanai.payment.RefundStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.OperationNotAllowedException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "payment", name = "refund")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Refund extends AssignedIdEntity {

    @Column(name = "charge_id", nullable = false, updatable = false)
    private UUID chargeId;

    @Column(nullable = false, updatable = false)
    private UUID reference;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "amount_cents", nullable = false, updatable = false)
    private int amountCents;

    @ElementCollection
    @CollectionTable(schema = "payment", name = "refund_line", joinColumns = @JoinColumn(name = "refund_id"))
    @OrderColumn(name = "position")
    private List<MoneyLine> lines = new ArrayList<>();

    @Column(nullable = false, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RefundStatus status;

    /** Null when the system gives money back by itself. */
    @Column(name = "requested_by", updatable = false)
    private UUID requestedBy;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "done_at")
    private Instant doneAt;

    @Version
    private Long version;

    public Refund(
            Charge charge,
            UUID reference,
            List<MoneyLine> lines,
            String reason,
            UUID requestedBy,
            boolean needsApproval,
            Instant now) {
        super(Ids.newId());
        this.chargeId = charge.getId();
        this.userId = charge.getUserId();
        this.reference = reference;
        this.lines.addAll(lines);
        this.amountCents = lines.stream().mapToInt(MoneyLine::amountCents).sum();
        this.reason = reason;
        this.requestedBy = requestedBy;
        this.status = needsApproval ? RefundStatus.AWAITING_APPROVAL : RefundStatus.PENDING;
        this.createdAt = now;
    }

    public void decide(boolean approve, UUID by) {
        if (status != RefundStatus.AWAITING_APPROVAL) {
            throw new BusinessRuleViolationException("This refund is not waiting for a decision.");
        }
        if (by.equals(requestedBy)) {
            throw new OperationNotAllowedException("Somebody else has to approve your refund.");
        }
        this.decidedBy = by;
        this.status = approve ? RefundStatus.PENDING : RefundStatus.REFUSED;
    }

    /** @return false when it had been noted before */
    public boolean paid(Instant now) {
        if (status != RefundStatus.PENDING) {
            return false;
        }
        this.status = RefundStatus.DONE;
        this.doneAt = now;
        return true;
    }
}
