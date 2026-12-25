package com.poshanai.offering.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.RecipeInput;
import com.poshanai.offering.SourceType;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(schema = "offering", name = "recipe_version")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeVersion extends AssignedIdEntity {

    @Column(name = "recipe_id", nullable = false, updatable = false)
    private UUID recipeId;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "version_no", nullable = false, updatable = false)
    private int versionNo;

    @Embedded
    private ReviewState review;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MealCategory category;

    @Column(nullable = false)
    private String cuisine;

    @Column(name = "prep_minutes", nullable = false)
    private int prepMinutes;

    @Column(name = "cook_minutes", nullable = false)
    private int cookMinutes;

    @Column(nullable = false)
    private int servings;

    @Column(name = "serving_size_g", nullable = false)
    private int servingSizeG;

    @Column(name = "for_sale", nullable = false)
    private boolean forSale;

    private String storage;

    @Column(name = "max_storage_celsius")
    private BigDecimal maxStorageCelsius;

    @Column(name = "min_core_celsius")
    private BigDecimal minCoreCelsius;

    @Column(name = "shelf_life_days")
    private Integer shelfLifeDays;

    private String reheating;

    @Column(name = "media_url")
    private String mediaUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false)
    private SourceType sourceType;

    @Column(name = "source_title")
    private String sourceTitle;

    @Column(name = "source_author")
    private String sourceAuthor;

    @Column(name = "source_link")
    private String sourceLink;

    private String licence;

    @Column(name = "licence_until")
    private LocalDate licenceUntil;

    @Column(name = "licence_unlimited", nullable = false)
    private boolean licenceUnlimited;

    @Column(name = "commercial_rights", nullable = false)
    private boolean commercialRights;

    @Column(name = "rights_declared", nullable = false)
    private boolean rightsDeclared;

    @Column(name = "licence_file")
    private byte[] licenceFile;

    @Column(name = "licence_file_type")
    private String licenceFileType;

    @Column(name = "licence_warned", nullable = false)
    private boolean licenceWarned;

    @ElementCollection
    @CollectionTable(
            schema = "offering",
            name = "recipe_version_line",
            joinColumns = @JoinColumn(name = "recipe_version_id"))
    @OrderColumn(name = "position")
    @BatchSize(size = 50)
    private List<VersionLine> lines = new ArrayList<>();

    @ElementCollection
    @CollectionTable(
            schema = "offering",
            name = "recipe_version_step",
            joinColumns = @JoinColumn(name = "recipe_version_id"))
    @OrderColumn(name = "position")
    @Column(name = "instruction", nullable = false)
    @BatchSize(size = 50)
    private List<String> steps = new ArrayList<>();

    @ElementCollection
    @CollectionTable(
            schema = "offering",
            name = "recipe_version_allergen",
            joinColumns = @JoinColumn(name = "recipe_version_id"))
    @Column(name = "allergen", nullable = false)
    @Enumerated(EnumType.STRING)
    @BatchSize(size = 50)
    private Set<Allergen> extraAllergens = new HashSet<>();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public RecipeVersion(UUID recipeId, UUID organisationId, int versionNo, RecipeInput input, Instant now) {
        super(Ids.newId());
        this.recipeId = recipeId;
        this.organisationId = organisationId;
        this.versionNo = versionNo;
        this.review = ReviewState.draft();
        write(input, now);
    }

    public void edit(RecipeInput input, Instant now) {
        review.requireEditable();
        write(input, now);
    }

    public void attachLicence(String contentType, byte[] file, Instant now) {
        review.requireEditable();
        this.licenceFileType = contentType;
        this.licenceFile = file;
        this.updatedAt = now;
    }

    public void licenceEndAnnounced() {
        this.licenceWarned = true;
    }

    /** Whether the declared rights cover cooking this for money on the given day. */
    public boolean maySellOn(LocalDate day) {
        return missingRightOn(day).isEmpty();
    }

    /** The right that is missing for selling, in words for the author. */
    public Optional<String> missingRightOn(LocalDate day) {
        if (!rightsDeclared) {
            return Optional.of("the declaration that the statements about the source are true");
        }
        if (!commercialRights) {
            return Optional.of("the right to prepare it commercially");
        }
        if (sourceType == SourceType.LICENSED) {
            if (licenceFile == null) {
                return Optional.of("the written permission");
            }
            if (!licenceUnlimited && (licenceUntil == null || licenceUntil.isBefore(day))) {
                return Optional.of("a licence that is still valid");
            }
        }
        return Optional.empty();
    }

    public String allText() {
        return String.join("\n", name, description, String.join("\n", steps));
    }

    private void write(RecipeInput input, Instant now) {
        this.name = input.name().strip();
        this.description = input.description().strip();
        this.category = input.category();
        this.cuisine = input.cuisine().strip();
        this.prepMinutes = input.prepMinutes();
        this.cookMinutes = input.cookMinutes();
        this.servings = input.servings();
        this.servingSizeG = input.servingSizeG();
        this.forSale = input.forSale();
        this.storage = input.storage();
        this.maxStorageCelsius = input.maxStorageCelsius();
        this.minCoreCelsius = input.minCoreCelsius();
        this.shelfLifeDays = input.shelfLifeDays();
        this.reheating = input.reheating();
        this.mediaUrl = input.mediaUrl();
        this.sourceType = input.source().type();
        this.sourceTitle = input.source().title();
        this.sourceAuthor = input.source().author();
        this.sourceLink = input.source().link();
        this.licence = input.source().licence();
        this.licenceUntil = input.source().licenceUntil();
        this.licenceUnlimited = input.source().licenceUnlimited();
        this.commercialRights = input.source().commercialRights();
        this.rightsDeclared = input.source().declared();
        this.licenceWarned = false;
        this.lines.clear();
        input.lines().forEach(line -> this.lines.add(new VersionLine(line)));
        this.steps.clear();
        this.steps.addAll(input.steps());
        this.extraAllergens.clear();
        this.extraAllergens.addAll(input.extraAllergens());
        this.updatedAt = now;
    }
}
