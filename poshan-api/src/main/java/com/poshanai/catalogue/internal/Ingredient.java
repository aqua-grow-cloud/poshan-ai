package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietClass;
import com.poshanai.catalogue.PurchaseChannel;
import com.poshanai.catalogue.ReviewStatus;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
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
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "catalogue", name = "ingredient")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ingredient extends AssignedIdEntity {

    @Column(name = "import_key", nullable = false, updatable = false)
    private String importKey;

    @Column(nullable = false)
    private String name;

    @Column(name = "german_shelf_name")
    private String germanShelfName;

    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_channel", nullable = false)
    private PurchaseChannel purchaseChannel;

    @Column(name = "grocery_category", nullable = false)
    private String groceryCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "diet_class", nullable = false)
    private DietClass dietClass;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReviewStatus status;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @ElementCollection
    @CollectionTable(
            schema = "catalogue",
            name = "ingredient_allergen",
            joinColumns = @JoinColumn(name = "ingredient_id"))
    @Column(name = "allergen", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<Allergen> allergens = EnumSet.noneOf(Allergen.class);

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private Ingredient(IngredientData data, Instant now) {
        super(Ids.newId());
        this.importKey = data.key();
        this.status = ReviewStatus.DRAFT;
        this.createdAt = now;
        apply(data, now);
    }

    public static Ingredient draft(IngredientData data, Instant now) {
        return new Ingredient(data, now);
    }

    /** Only a draft may be rewritten by an import: reviewed and published content never changes silently. */
    public void rewriteDraft(IngredientData data, Instant now) {
        if (status != ReviewStatus.DRAFT) {
            throw new BusinessRuleViolationException("Only a draft ingredient can be changed.");
        }
        apply(data, now);
    }

    /** True when an import would not change anything: the same content under the same key. */
    public boolean matches(IngredientData data) {
        return name.equals(data.name())
                && Objects.equals(germanShelfName, data.germanShelfName())
                && purchaseChannel == data.purchaseChannel()
                && groceryCategory.equals(data.groceryCategory())
                && dietClass == data.dietClass()
                && allergens.equals(data.allergens());
    }

    public void moveTo(ReviewStatus target, UUID operatorUserId, Instant now) {
        if (!status.canMoveTo(target)) {
            throw new BusinessRuleViolationException("An ingredient cannot go from " + status + " to " + target + ".");
        }
        this.status = target;
        this.updatedAt = now;
        switch (target) {
            case REVIEWED -> this.reviewedBy = operatorUserId;
            case PUBLISHED -> this.publishedAt = now;
            case DRAFT -> {
                this.reviewedBy = null;
                this.publishedAt = null;
            }
        }
    }

    private void apply(IngredientData data, Instant now) {
        this.name = data.name();
        this.germanShelfName = data.germanShelfName();
        this.purchaseChannel = data.purchaseChannel();
        this.groceryCategory = data.groceryCategory();
        this.dietClass = data.dietClass();
        this.allergens.clear();
        this.allergens.addAll(data.allergens());
        this.updatedAt = now;
    }
}
