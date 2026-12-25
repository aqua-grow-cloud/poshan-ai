package com.poshanai.payment.internal;

import com.poshanai.payment.RateKind;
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

@Entity
@Table(schema = "payment", name = "partner_rate")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PartnerRate extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private RateKind kind;

    @Column(name = "amount_cents", nullable = false, updatable = false)
    private int amountCents;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private LocalDate validFrom;

    @Column(name = "set_by", nullable = false, updatable = false)
    private UUID setBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public PartnerRate(
            UUID organisationId, RateKind kind, int amountCents, LocalDate validFrom, UUID setBy, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.kind = kind;
        this.amountCents = amountCents;
        this.validFrom = validFrom;
        this.setBy = setBy;
        this.createdAt = now;
    }
}
