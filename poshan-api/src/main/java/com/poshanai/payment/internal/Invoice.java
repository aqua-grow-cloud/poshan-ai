package com.poshanai.payment.internal;

import com.poshanai.payment.InvoiceKind;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Written once and never changed. Its lines are those of the charge or the refund it belongs to. */
@Entity
@Table(schema = "payment", name = "invoice")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Invoice extends AssignedIdEntity {

    @Column(nullable = false, updatable = false)
    private long number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private InvoiceKind kind;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "charge_id", nullable = false, updatable = false)
    private UUID chargeId;

    @Column(name = "refund_id", updatable = false)
    private UUID refundId;

    @Column(nullable = false, updatable = false)
    private String seller;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    public Invoice(long number, UUID userId, UUID chargeId, UUID refundId, String seller, Instant now) {
        super(Ids.newId());
        this.number = number;
        this.kind = refundId == null ? InvoiceKind.INVOICE : InvoiceKind.CREDIT_NOTE;
        this.userId = userId;
        this.chargeId = chargeId;
        this.refundId = refundId;
        this.seller = seller;
        this.issuedAt = now;
    }
}
