package com.poshanai.customer.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.customer.NutritionGoal;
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
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "customer", name = "dietary_profile")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DietaryWishes extends AssignedIdEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    private DietTag diet;

    @ElementCollection
    @CollectionTable(schema = "customer", name = "excluded_ingredient", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "ingredient_id", nullable = false)
    private Set<UUID> excludedIngredientIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "customer", name = "liked_cuisine", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "cuisine", nullable = false)
    private Set<String> cuisines = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "customer", name = "nutrition_goal", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "goal", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<NutritionGoal> goals = new HashSet<>();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public DietaryWishes(UUID userId) {
        super(Ids.newId());
        this.userId = userId;
    }

    public void write(DietTag diet, Set<UUID> excluded, Set<String> cuisines, Set<NutritionGoal> goals, Instant now) {
        this.diet = diet;
        this.excludedIngredientIds.retainAll(excluded);
        this.excludedIngredientIds.addAll(excluded);
        this.cuisines.retainAll(cuisines);
        this.cuisines.addAll(cuisines);
        this.goals.retainAll(goals);
        this.goals.addAll(goals);
        this.updatedAt = now;
    }
}
