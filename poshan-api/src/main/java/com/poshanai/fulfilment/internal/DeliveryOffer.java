package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.OfferStatus;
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

/** One question to one delivery partner: do you take this run? */
@Entity
@Table(schema = "fulfilment", name = "delivery_offer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryOffer extends AssignedIdEntity {

    @Column(name = "run_id", nullable = false, updatable = false)
    private UUID runId;

    @Column(name = "courier_id", nullable = false, updatable = false)
    private UUID courierId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferStatus status;

    /** Per box. */
    @Column(name = "pay_cents", nullable = false, updatable = false)
    private int payCents;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    @Column(name = "respond_by", nullable = false, updatable = false)
    private Instant respondBy;

    private String answer;

    @Version
    private Long version;

    public DeliveryOffer(UUID runId, UUID courierId, int payCents, Instant now, Instant respondBy) {
        super(Ids.newId());
        this.runId = runId;
        this.courierId = courierId;
        this.payCents = payCents;
        this.sentAt = now;
        this.respondBy = respondBy;
        this.status = OfferStatus.OPEN;
    }

    public void requireAnswerable(Instant now) {
        if (status == OfferStatus.WITHDRAWN) {
            throw new BusinessRuleViolationException(
                    "This run is no longer available. Somebody else may have taken it.");
        }
        if (status != OfferStatus.OPEN || !now.isBefore(respondBy)) {
            throw new BusinessRuleViolationException("This offer can no longer be answered. It is "
                    + (status == OfferStatus.OPEN ? OfferStatus.EXPIRED : status) + ".");
        }
    }

    public void end(OfferStatus status, String answer) {
        this.status = status;
        this.answer = answer;
    }
}
