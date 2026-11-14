package com.poshanai.profile.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import com.poshanai.profile.Diet;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One person's preferences. Owned by exactly one user and read only through that user's id. */
@Entity
@Table(schema = "profile", name = "food_profile")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodProfile extends AssignedIdEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Diet diet;

    @Column(name = "max_cooking_minutes")
    private Integer maxCookingMinutes;

    @ElementCollection
    @CollectionTable(
            schema = "profile",
            name = "profile_cuisine_preference",
            joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "cuisine", nullable = false)
    private Set<String> cuisines = new LinkedHashSet<>();

    @ElementCollection
    @CollectionTable(
            schema = "profile",
            name = "profile_excluded_ingredient",
            joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "ingredient_id", nullable = false)
    private Set<UUID> excludedIngredientIds = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private FoodProfile(UUID userId, Instant now) {
        super(Ids.newId());
        this.userId = userId;
        this.diet = Diet.ANY;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static FoodProfile startedFor(UUID userId, Instant now) {
        return new FoodProfile(userId, now);
    }

    /** Replaces everything: what the person sends is what is stored. */
    public void replaceWith(
            Diet diet,
            Integer maxCookingMinutes,
            Collection<String> cuisines,
            Collection<UUID> excludedIngredientIds,
            Instant now) {
        this.diet = diet;
        this.maxCookingMinutes = maxCookingMinutes;
        this.cuisines.clear();
        this.cuisines.addAll(cuisines);
        this.excludedIngredientIds.clear();
        this.excludedIngredientIds.addAll(excludedIngredientIds);
        this.updatedAt = now;
    }
}
