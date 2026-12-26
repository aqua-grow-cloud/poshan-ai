package com.poshanai.payment.internal;

import com.poshanai.market.Market;
import com.poshanai.payment.InvoiceKind;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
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

    /** The market and its tax year; empty for invoices from before there were series. */
    @Column(nullable = false, updatable = false)
    private String series;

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

    /** The names of the taxes, with commas between them. */
    @Column(name = "tax_shares", nullable = false, updatable = false)
    private String taxShares;

    @Column(updatable = false)
    private String place;

    @Column(name = "service_code", updatable = false)
    private String serviceCode;

    @Column(updatable = false)
    private String note;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    /**
     * @param refund null for the invoice of the charge itself
     * @param corrected the invoice a refund belongs to, if there is one; its credit note names the same taxes
     */
    public Invoice(
            String series, long number, Charge charge, Refund refund, Invoice corrected, Market market, Instant now) {
        super(Ids.newId());
        this.series = series;
        this.number = number;
        this.kind = refund == null ? InvoiceKind.INVOICE : InvoiceKind.CREDIT_NOTE;
        this.userId = charge.getUserId();
        this.chargeId = charge.getId();
        this.refundId = refund == null ? null : refund.getId();
        this.seller = market.seller();
        this.taxShares =
                corrected == null ? String.join(",", market.taxShares(charge.getRegion())) : corrected.taxShares;
        this.place = market.region(charge.getRegion())
                .map(region -> region.name() + " (" + region.code() + ")")
                .orElse(null);
        this.serviceCode = market.tax().serviceCode();
        this.note = market.tax().invoiceNote();
        this.issuedAt = now;
    }

    /** The full number as it stands on the paper. Indian law allows at most 16 characters. */
    public String fullNumber() {
        return series.isEmpty() ? "%08d".formatted(number) : "%s-%07d".formatted(series, number);
    }

    public List<String> taxShareNames() {
        return List.of(taxShares.split(","));
    }
}
