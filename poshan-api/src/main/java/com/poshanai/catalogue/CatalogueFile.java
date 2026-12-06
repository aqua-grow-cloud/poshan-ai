package com.poshanai.catalogue;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * The import file: what the operator uploads and what the knowledge-base pipeline will write. Version 1.
 * Every item lands as DRAFT. Items refer to each other by their stable {@code key}.
 */
public record CatalogueFile(
        @Min(1) @Max(1) int formatVersion,
        @Size(max = 20) List<@Valid @NotNull SourceEntry> sources,
        @Size(max = 100) List<@Valid @NotNull CategoryEntry> categories,
        @Size(max = 500) List<@Valid @NotNull IngredientEntry> ingredients,
        @Size(max = 300) List<@Valid @NotNull RecipeEntry> recipes) {

    public static final String KEY_PATTERN = "[a-z0-9][a-z0-9_-]{0,79}";

    public CatalogueFile {
        sources = sources == null ? List.of() : sources;
        categories = categories == null ? List.of() : categories;
        ingredients = ingredients == null ? List.of() : ingredients;
        recipes = recipes == null ? List.of() : recipes;
    }

    /** Where composition values come from, for example USDA FoodData Central or the Indian Food Composition Tables. */
    public record SourceEntry(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 50) String version,
            @Size(max = 200) String licence) {}

    /**
     * A node of the category tree. {@code parentKey} names another category of this file, or is null for a top
     * level one. A category already in the catalogue keeps its place: the file never moves it.
     */
    public record CategoryEntry(
            @NotBlank @Pattern(regexp = KEY_PATTERN) String key,
            @NotBlank @Size(max = 80) String name,
            @Pattern(regexp = KEY_PATTERN) String parentKey) {}

    public record IngredientEntry(
            @NotBlank @Pattern(regexp = KEY_PATTERN) String key,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 120) String germanShelfName,
            @NotNull PurchaseChannel purchaseChannel,
            @NotBlank @Size(max = 60) String groceryCategory,
            @NotNull DietClass dietClass,
            @Size(max = 14) List<@NotNull Allergen> allergens,
            @Valid CompositionEntry composition) {

        public IngredientEntry {
            allergens = allergens == null ? List.of() : allergens;
        }
    }

    /**
     * Values per 100 g. A missing value stays null and is shown as missing; it is never read as zero. The
     * sourced {@code kcal} is accepted and kept but not used: calories are calculated from the macros.
     */
    public record CompositionEntry(
            @NotBlank @Size(max = 100) String sourceName,
            @NotBlank @Size(max = 50) String sourceVersion,
            @NotBlank @Size(max = 200) String sourceRecordRef,
            @DecimalMin("0") BigDecimal kcal,
            @DecimalMin("0") BigDecimal proteinG,
            @DecimalMin("0") BigDecimal carbsG,
            @DecimalMin("0") BigDecimal fatG,
            @DecimalMin("0") BigDecimal fibreG) {}

    public record RecipeEntry(
            @NotBlank @Pattern(regexp = KEY_PATTERN) String key,
            RecipeKind kind,
            @NotBlank @Size(max = 160) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 60) String cuisine,
            @Min(0) @Max(1440) int prepMinutes,
            @Min(0) @Max(1440) int cookMinutes,
            @NotNull Difficulty difficulty,
            @Min(1) @Max(50) int servings,
            @Size(max = 300) String sourceVideoRef,
            @NotEmpty @Size(max = 60) List<@Valid @NotNull RecipeIngredientEntry> ingredients,
            @Size(max = 60) List<@NotBlank @Size(max = 2000) String> steps,
            @Size(max = 20) List<@NotBlank @Pattern(regexp = KEY_PATTERN) String> categories,
            @Size(max = 30) List<@Valid @NotNull AttributeValueEntry> attributes) {

        /** The kind defaults to a meal and the steps to none; a kind that needs steps is checked with the file. */
        public RecipeEntry {
            kind = kind == null ? RecipeKind.MEAL : kind;
            steps = steps == null ? List.of() : steps;
            categories = categories == null ? List.of() : categories;
            attributes = attributes == null ? List.of() : attributes;
        }
    }

    /**
     * Values of one attribute of a recipe, named as the operator named them (ignoring case). The class, the attribute
     * and every value must already exist, and the class must apply to the recipe's categories.
     */
    public record AttributeValueEntry(
            @NotBlank @Size(max = 80) String attributeClass,
            @NotBlank @Size(max = 80) String attribute,
            @NotEmpty @Size(max = 30) List<@NotBlank @Size(max = 80) String> values) {}

    public record RecipeIngredientEntry(
            @NotBlank String ingredientKey,

            @NotNull @DecimalMin(value = "0", inclusive = false)
            BigDecimal quantityG,

            boolean estimated,
            @Size(max = 200) String note) {}
}
