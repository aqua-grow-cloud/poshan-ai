package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.Difficulty;
import com.poshanai.catalogue.RecipeKind;
import com.poshanai.catalogue.RecipeOrigin;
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
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

/**
 * A knowledge-base recipe. Nutrition is not stored here: it is computed from the lines and the composition
 * of their ingredients, so it can never disagree with them.
 */
@Entity
@Table(schema = "catalogue", name = "recipe")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Recipe extends AssignedIdEntity {

    @Column(name = "import_key", nullable = false, updatable = false)
    private String importKey;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private String cuisine;

    @Column(name = "prep_minutes", nullable = false)
    private int prepMinutes;

    @Column(name = "cook_minutes", nullable = false)
    private int cookMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Difficulty difficulty;

    @Column(nullable = false)
    private int servings;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RecipeKind kind = RecipeKind.MEAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReviewStatus status;

    @Column(name = "source_video_ref")
    private String sourceVideoRef;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private RecipeOrigin origin = RecipeOrigin.KNOWLEDGE_BASE;

    /** For an adapted recipe: the catalogue recipe it was made from. */
    @Column(name = "parent_recipe_id", updatable = false)
    private UUID parentRecipeId;

    /** For an adapted recipe: the one person it belongs to. Knowledge-base recipes belong to nobody. */
    @Column(name = "owner_user_id", updatable = false)
    private UUID ownerUserId;

    @Column(name = "family_group_id", updatable = false)
    private UUID familyGroupId;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @ElementCollection
    @CollectionTable(schema = "catalogue", name = "recipe_ingredient", joinColumns = @JoinColumn(name = "recipe_id"))
    @OrderColumn(name = "position")
    @BatchSize(size = 50)
    private List<RecipeLine> lines = new ArrayList<>();

    @ElementCollection
    @CollectionTable(schema = "catalogue", name = "recipe_step", joinColumns = @JoinColumn(name = "recipe_id"))
    @OrderColumn(name = "position")
    @Column(name = "instruction", nullable = false)
    @BatchSize(size = 50)
    private List<String> steps = new ArrayList<>();

    @ElementCollection
    @CollectionTable(schema = "catalogue", name = "recipe_diet_tag", joinColumns = @JoinColumn(name = "recipe_id"))
    @Column(name = "tag", nullable = false)
    @Enumerated(EnumType.STRING)
    @BatchSize(size = 50)
    private Set<DietTag> dietTags = EnumSet.noneOf(DietTag.class);

    /** The categories this recipe sits in. Classifying is not reviewed content: it can change in any state. */
    @ElementCollection
    @CollectionTable(schema = "catalogue", name = "recipe_category", joinColumns = @JoinColumn(name = "recipe_id"))
    @Column(name = "category_id", nullable = false)
    @BatchSize(size = 50)
    private Set<UUID> categoryIds = new HashSet<>();

    /** The attribute values (options) chosen for this recipe. Like categories, not reviewed content. */
    @ElementCollection
    @CollectionTable(
            schema = "catalogue",
            name = "recipe_attribute_option",
            joinColumns = @JoinColumn(name = "recipe_id"))
    @Column(name = "option_id", nullable = false)
    @BatchSize(size = 50)
    private Set<UUID> attributeOptionIds = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    private Recipe(RecipeData data, Instant now) {
        super(Ids.newId());
        this.importKey = data.key();
        this.status = ReviewStatus.DRAFT;
        this.createdAt = now;
        apply(data, now);
    }

    private Recipe(
            UUID ownerUserId,
            UUID familyGroupId,
            UUID parentRecipeId,
            RecipeData data,
            Set<DietTag> tags,
            Instant now) {
        super(Ids.newId());
        // A colon cannot appear in an import key, so an adapted recipe's key can never clash with an imported one.
        this.importKey = "adapted:" + getId();
        this.origin = RecipeOrigin.AI_ADAPTED;
        this.parentRecipeId = parentRecipeId;
        this.ownerUserId = ownerUserId;
        this.familyGroupId = familyGroupId;
        this.status = ReviewStatus.PUBLISHED;
        this.publishedAt = now;
        this.createdAt = now;
        apply(data, now);
        this.dietTags.addAll(tags);
    }

    /** A variant of a catalogue recipe for one person, available to them at once: its ingredients are all published. */
    public static Recipe adaptedFor(
            UUID ownerUserId,
            UUID familyGroupId,
            UUID parentRecipeId,
            RecipeData data,
            Set<DietTag> tags,
            Instant now) {
        return new Recipe(ownerUserId, familyGroupId, parentRecipeId, data, tags, now);
    }

    /**
     * Whether this person may see the recipe: a published knowledge-base recipe is for everyone, an adapted one only
     * for its owner. The single place that rule is written down.
     */
    public boolean isVisibleTo(UUID viewerUserId) {
        return status == ReviewStatus.PUBLISHED && (!isAdapted() || ownerUserId.equals(viewerUserId));
    }

    public boolean isAdapted() {
        return origin == RecipeOrigin.AI_ADAPTED;
    }

    public static Recipe draft(RecipeData data, Instant now) {
        return new Recipe(data, now);
    }

    /** Only a draft may be rewritten by an import: reviewed and published content never changes silently. */
    public void rewriteDraft(RecipeData data, Instant now) {
        if (isAdapted() || status != ReviewStatus.DRAFT) {
            throw new BusinessRuleViolationException("Only a draft recipe can be changed.");
        }
        apply(data, now);
    }

    /** True when an import would not change anything: the same content under the same key. */
    public boolean matches(RecipeData data) {
        if (lines.size() != data.lines().size()) {
            return false;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).sameAs(data.lines().get(i))) {
                return false;
            }
        }
        return kind == data.kind()
                && name.equals(data.name())
                && description.equals(data.description() == null ? "" : data.description())
                && cuisine.equals(data.cuisine())
                && prepMinutes == data.prepMinutes()
                && cookMinutes == data.cookMinutes()
                && difficulty == data.difficulty()
                && servings == data.servings()
                && Objects.equals(sourceVideoRef, data.sourceVideoRef())
                && steps.equals(data.steps());
    }

    /** The diet tags are worked out by the caller from the ingredients and stored when the recipe is published. */
    public void moveTo(ReviewStatus target, UUID operatorUserId, Set<DietTag> tagsWhenPublished, Instant now) {
        if (!status.canMoveTo(target)) {
            throw new BusinessRuleViolationException("A recipe cannot go from " + status + " to " + target + ".");
        }
        this.status = target;
        this.updatedAt = now;
        switch (target) {
            case REVIEWED -> this.reviewedBy = operatorUserId;
            case PUBLISHED -> {
                this.publishedAt = now;
                this.dietTags.clear();
                this.dietTags.addAll(tagsWhenPublished);
            }
            case DRAFT -> {
                this.reviewedBy = null;
                this.publishedAt = null;
                this.dietTags.clear();
            }
        }
    }

    /** Replaces the categories of a catalogue recipe; the caller has checked that they exist. */
    public void classifyAs(Set<UUID> categories, Instant now) {
        if (isAdapted()) {
            throw new BusinessRuleViolationException("Only a catalogue recipe can be put in categories.");
        }
        this.categoryIds.clear();
        this.categoryIds.addAll(categories);
        this.updatedAt = now;
    }

    /** Replaces the attribute values of a catalogue recipe; the caller has checked that they fit it. */
    public void describeAs(Set<UUID> optionIds, Instant now) {
        if (isAdapted()) {
            throw new BusinessRuleViolationException("Only a catalogue recipe can be described by attributes.");
        }
        this.attributeOptionIds.clear();
        this.attributeOptionIds.addAll(optionIds);
        this.updatedAt = now;
    }

    public int totalMinutes() {
        return prepMinutes + cookMinutes;
    }

    private void apply(RecipeData data, Instant now) {
        this.kind = data.kind();
        this.name = data.name();
        this.description = data.description() == null ? "" : data.description();
        this.cuisine = data.cuisine();
        this.prepMinutes = data.prepMinutes();
        this.cookMinutes = data.cookMinutes();
        this.difficulty = data.difficulty();
        this.servings = data.servings();
        this.sourceVideoRef = data.sourceVideoRef();
        this.lines.clear();
        this.lines.addAll(data.lines());
        this.steps.clear();
        this.steps.addAll(data.steps());
        this.updatedAt = now;
    }
}
