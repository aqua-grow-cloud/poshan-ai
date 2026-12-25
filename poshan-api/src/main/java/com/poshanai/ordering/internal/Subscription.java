package com.poshanai.ordering.internal;

import com.poshanai.offering.MealCategory;
import com.poshanai.ordering.CheckoutRequest;
import com.poshanai.ordering.SubscriptionStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.DeliveryWindow;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "ordering", name = "subscription")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Subscription extends AssignedIdEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "contract_no", nullable = false, updatable = false)
    private String contractNo;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private UUID planId;

    @Column(name = "plan_name", nullable = false)
    private String planName;

    /** Whose clock counts. Follows the delivery address. */
    @Column(name = "area_id", nullable = false)
    private UUID areaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status;

    @Column(nullable = false, updatable = false)
    private int portions;

    @ElementCollection
    @CollectionTable(
            schema = "ordering",
            name = "subscription_category",
            joinColumns = @JoinColumn(name = "subscription_id"))
    @Column(name = "category", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<MealCategory> categories = new HashSet<>();

    @ElementCollection
    @CollectionTable(
            schema = "ordering",
            name = "subscription_day",
            joinColumns = @JoinColumn(name = "subscription_id"))
    @Column(name = "weekday", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<DayOfWeek> days = new HashSet<>();

    @ElementCollection
    @CollectionTable(
            schema = "ordering",
            name = "subscription_window",
            joinColumns = @JoinColumn(name = "subscription_id"))
    @Column(name = "delivery_window", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<DeliveryWindow> windows = new HashSet<>();

    @Column(name = "start_week", nullable = false, updatable = false)
    private LocalDate startWeek;

    @Column(name = "end_week")
    private LocalDate endWeek;

    @Column(name = "pause_from")
    private LocalDate pauseFrom;

    @Column(name = "pause_until")
    private LocalDate pauseUntil;

    @Column(name = "pause_reminded", nullable = false)
    private boolean pauseReminded;

    @Column(name = "payment_method", nullable = false)
    private String paymentMethod;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Version
    private Long version;

    public Subscription(
            UUID userId,
            String contractNo,
            String planName,
            UUID areaId,
            CheckoutRequest request,
            String paymentMethod,
            Instant now,
            Instant expiresAt) {
        super(Ids.newId());
        this.userId = userId;
        this.contractNo = contractNo;
        this.planId = request.planId();
        this.planName = planName;
        this.areaId = areaId;
        this.status = SubscriptionStatus.PENDING_PAYMENT;
        this.portions = request.portions();
        this.categories.addAll(request.categories());
        this.days.addAll(request.days());
        this.windows.addAll(request.windows());
        this.startWeek = request.startWeek();
        this.paymentMethod = paymentMethod;
        this.createdAt = now;
        this.expiresAt = expiresAt;
    }

    public void activate() {
        requireStatus(SubscriptionStatus.PENDING_PAYMENT);
        this.status = SubscriptionStatus.ACTIVE;
    }

    public void useMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public void moveTo(UUID areaId) {
        this.areaId = areaId;
    }

    public void pause(LocalDate from, LocalDate until) {
        if (status != SubscriptionStatus.ACTIVE && status != SubscriptionStatus.PAUSED) {
            throw new BusinessRuleViolationException("Only a running subscription can be paused.");
        }
        this.status = SubscriptionStatus.PAUSED;
        this.pauseFrom = from;
        this.pauseUntil = until;
        this.pauseReminded = false;
    }

    /** Ends the pause before the given week. */
    public void resume(LocalDate week) {
        requireStatus(SubscriptionStatus.PAUSED);
        if (week.isAfter(pauseFrom)) {
            this.pauseUntil = week.isBefore(pauseUntil) ? week : pauseUntil;
        } else {
            this.pauseFrom = null;
            this.pauseUntil = null;
        }
        this.status = SubscriptionStatus.ACTIVE;
    }

    public void pauseEndAnnounced() {
        this.pauseReminded = true;
    }

    public void unpaid() {
        this.status = SubscriptionStatus.PAST_DUE;
    }

    /** The customer gave another card after a week was not paid. */
    public void recover() {
        requireStatus(SubscriptionStatus.PAST_DUE);
        this.status = endWeek == null ? SubscriptionStatus.ACTIVE : SubscriptionStatus.CANCELLING;
    }

    public void cancelFrom(LocalDate week) {
        this.endWeek = week;
        if (status != SubscriptionStatus.PAST_DUE) {
            this.status = SubscriptionStatus.CANCELLING;
        }
    }

    public void end(Instant now) {
        this.status = SubscriptionStatus.ENDED;
        this.endedAt = now;
    }

    public boolean runsIn(LocalDate week) {
        boolean paused = pauseFrom != null && !week.isBefore(pauseFrom) && week.isBefore(pauseUntil);
        return !week.isBefore(startWeek) && (endWeek == null || week.isBefore(endWeek)) && !paused;
    }

    private void requireStatus(SubscriptionStatus expected) {
        if (status != expected) {
            throw new BusinessRuleViolationException("This is not possible while the subscription is " + status + ".");
        }
    }
}
