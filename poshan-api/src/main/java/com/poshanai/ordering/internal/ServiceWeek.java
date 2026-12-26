package com.poshanai.ordering.internal;

import com.poshanai.ordering.WeekStatus;
import com.poshanai.platform.AssignedIdEntity;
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

/** One week of one subscription: what is locked, charged and refunded together. */
@Entity
@Table(schema = "ordering", name = "service_week")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceWeek extends AssignedIdEntity {

    @Column(name = "subscription_id", nullable = false, updatable = false)
    private UUID subscriptionId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "area_id", nullable = false)
    private UUID areaId;

    @Column(nullable = false, updatable = false)
    private LocalDate week;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WeekStatus status;

    @Column(nullable = false)
    private boolean prepaid;

    @Column(name = "charge_id")
    private UUID chargeId;

    /** For one delivery. Fixed when the week is paid. */
    @Column(name = "delivery_fee_cents", nullable = false)
    private int deliveryFeeCents;

    @Column(name = "decline_announced", nullable = false)
    private boolean declineAnnounced;

    @Column(name = "locked_at")
    private Instant lockedAt;

    /** The time we announced for the payment, where one has to be announced; null until the notice has left. */
    @Column(name = "charge_from")
    private Instant chargeFrom;

    @Version
    private Long version;

    public ServiceWeek(Subscription subscription, LocalDate week, int deliveryFeeCents) {
        super(Ids.newId());
        this.subscriptionId = subscription.getId();
        this.userId = subscription.getUserId();
        this.areaId = subscription.getAreaId();
        this.week = week;
        this.deliveryFeeCents = deliveryFeeCents;
        this.status = WeekStatus.OPEN;
    }

    public void owes(UUID chargeId) {
        this.chargeId = chargeId;
    }

    public void paidInAdvance() {
        this.prepaid = true;
    }

    public void useFee(int deliveryFeeCents) {
        this.deliveryFeeCents = deliveryFeeCents;
    }

    public void deliverIn(UUID areaId) {
        this.areaId = areaId;
    }

    public void lock(boolean nothingToPay, Instant now) {
        this.status = nothingToPay ? WeekStatus.PAID : WeekStatus.LOCKED;
        this.lockedAt = now;
    }

    public void chargeAnnounced(Instant from) {
        this.chargeFrom = from;
    }

    public void paid() {
        this.status = WeekStatus.PAID;
    }

    public void unpaid() {
        this.status = WeekStatus.UNPAID;
    }

    public void cancel() {
        this.status = WeekStatus.CANCELLED;
    }

    public void declineAnnounced() {
        this.declineAnnounced = true;
    }

    /** Whether money for it has arrived. */
    public boolean isPaidFor() {
        return prepaid || status == WeekStatus.PAID;
    }
}
