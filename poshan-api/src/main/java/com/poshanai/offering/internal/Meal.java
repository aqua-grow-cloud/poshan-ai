package com.poshanai.offering.internal;

import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealInput;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(schema = "offering", name = "meal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Meal extends AssignedIdEntity {

    /** The recipe, not one version of it: a corrected version reaches every week that is not locked yet. */
    @Column(name = "recipe_id", nullable = false, updatable = false)
    private UUID recipeId;

    /** The country code of the market: the price is in its currency and only kitchens there cook the meal. */
    @Column(nullable = false, updatable = false)
    private String market;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MealCategory category;

    @Column(name = "portion_g", nullable = false)
    private int portionG;

    @Column(nullable = false)
    private String packaging;

    /** Days after packing. Food is packed the day before it is eaten, so one day is the least. */
    @Column(name = "use_by_days", nullable = false)
    private int useByDays;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(name = "tax_percent", nullable = false)
    private BigDecimal taxPercent;

    @Column(nullable = false)
    private boolean active;

    @ElementCollection
    @CollectionTable(schema = "offering", name = "meal_kitchen", joinColumns = @JoinColumn(name = "meal_id"))
    @Column(name = "kitchen_id", nullable = false)
    @BatchSize(size = 50)
    private Set<UUID> kitchenIds = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public Meal(UUID recipeId, String market, MealInput input, Instant now) {
        super(Ids.newId());
        this.recipeId = recipeId;
        this.market = market;
        this.createdAt = now;
        write(input, now);
    }

    public void write(MealInput input, Instant now) {
        this.category = input.category();
        this.portionG = input.portionG();
        this.packaging = input.packaging().strip();
        this.useByDays = input.useByDays();
        this.priceCents = input.priceCents();
        this.taxPercent = input.taxPercent();
        this.kitchenIds.retainAll(input.kitchenIds());
        this.kitchenIds.addAll(input.kitchenIds());
        this.updatedAt = now;
    }

    public void activate(boolean active, Instant now) {
        this.active = active;
        this.updatedAt = now;
    }
}
