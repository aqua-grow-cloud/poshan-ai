package com.poshanai.ordering.internal;

import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.OnTheWay;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.DeliveryWindow;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One portion of one meal on one day for one customer. */
@Entity
@Table(schema = "ordering", name = "customer_meal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerMeal extends AssignedIdEntity {

    @Column(name = "service_week_id", nullable = false, updatable = false)
    private UUID serviceWeekId;

    @Column(name = "subscription_id", nullable = false, updatable = false)
    private UUID subscriptionId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "service_date", nullable = false, updatable = false)
    private LocalDate serviceDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MealCategory category;

    @Column(name = "portion_no", nullable = false, updatable = false)
    private int portionNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MealStatus status;

    @Enumerated(EnumType.STRING)
    private MealReason reason;

    /** The customer picked this meal, or left it out. It is not replaced by what the plan says. */
    @Column(nullable = false)
    private boolean chosen;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_window")
    private DeliveryWindow window;

    @Column(name = "meal_id")
    private UUID mealId;

    @Column(name = "recipe_id")
    private UUID recipeId;

    @Column(name = "recipe_version_id")
    private UUID recipeVersionId;

    @Column(nullable = false)
    private String name = "";

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(name = "tax_percent", nullable = false)
    private BigDecimal taxPercent = BigDecimal.ZERO;

    @Column(name = "kitchen_id")
    private UUID kitchenId;

    @Column(name = "courier_id")
    private UUID courierId;

    @Column(nullable = false)
    private boolean changed;

    private String driver;

    @Column(name = "expected_at")
    private Instant expectedAt;

    /** The customer tells it to the driver, which proves that the box was handed over. */
    @Column(name = "handover_code")
    private String handoverCode;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Version
    private Long version;

    public CustomerMeal(ServiceWeek week, LocalDate serviceDate, MealCategory category, int portionNo) {
        super(Ids.newId());
        this.serviceWeekId = week.getId();
        this.subscriptionId = week.getSubscriptionId();
        this.userId = week.getUserId();
        this.serviceDate = serviceDate;
        this.category = category;
        this.portionNo = portionNo;
        this.status = MealStatus.SCHEDULED;
    }

    /** Before the lock only: what will be served, at today's price and recipe version. */
    public void plan(MealOffer meal, DeliveryWindow window) {
        requirePlannable();
        this.status = MealStatus.SCHEDULED;
        this.reason = null;
        this.window = window;
        this.mealId = meal.mealId();
        this.recipeId = meal.recipeId();
        this.recipeVersionId = meal.recipeVersionId();
        this.name = meal.name();
        this.priceCents = meal.priceCents();
        this.taxPercent = meal.taxPercent();
    }

    /** For a week that is already paid: the recipe version may still move on, the price may not. */
    public void useVersionOf(MealOffer meal) {
        requirePlannable();
        this.recipeVersionId = meal.recipeVersionId();
        this.name = meal.name();
    }

    /** Before the lock only: this meal is left out. */
    public void leaveOut(MealReason reason) {
        requirePlannable();
        this.status = MealStatus.SKIPPED;
        this.reason = reason;
    }

    /** Takes a skipped meal back in as it was. */
    public void takeBack() {
        requirePlannable();
        this.status = MealStatus.SCHEDULED;
        this.reason = null;
    }

    public void markChosen(boolean chosen) {
        this.chosen = chosen;
    }

    public void moveTo(MealStatus target) {
        if (!status.canMoveTo(target)) {
            throw new BusinessRuleViolationException("A meal cannot go from " + status + " to " + target + ".");
        }
        this.status = target;
    }

    public void stop(MealStatus target, MealReason reason) {
        moveTo(target);
        this.reason = reason;
    }

    public void cookedBy(UUID kitchenId) {
        this.changed |= this.kitchenId != null && !this.kitchenId.equals(kitchenId);
        this.kitchenId = kitchenId;
    }

    public void deliveredBy(UUID courierId) {
        this.changed |= this.courierId != null && !this.courierId.equals(courierId);
        this.courierId = courierId;
    }

    /** Again when another driver takes over on the way. */
    public void onTheWay(OnTheWay trip) {
        if (status != MealStatus.OUT_FOR_DELIVERY) {
            moveTo(MealStatus.OUT_FOR_DELIVERY);
        }
        this.driver = trip.driver();
        this.expectedAt = trip.expectedAt();
        this.handoverCode = trip.handoverCode();
    }

    public void delivered(Instant at) {
        moveTo(MealStatus.DELIVERED);
        this.deliveredAt = at;
    }

    private void requirePlannable() {
        if (status != MealStatus.SCHEDULED && status != MealStatus.SKIPPED) {
            throw new BusinessRuleViolationException("This meal cannot be changed any more.");
        }
    }
}
