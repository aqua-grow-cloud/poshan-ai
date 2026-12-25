package com.poshanai.offering;

import com.poshanai.catalogue.Allergen;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Everything an author writes about a recipe. */
public record RecipeInput(
        @NotBlank @Size(max = 150) String name,
        @NotNull @Size(max = 2000) String description,
        @NotNull MealCategory category,
        @NotBlank @Size(max = 60) String cuisine,
        @Min(0) @Max(1440) int prepMinutes,
        @Min(0) @Max(1440) int cookMinutes,
        @Min(1) @Max(200) int servings,
        @Min(1) @Max(3000) int servingSizeG,
        boolean forSale,
        @NotNull @Size(max = 60) List<@Valid RecipeLineInput> lines,
        @NotNull @Size(max = 60) List<@NotBlank @Size(max = 1000) String> steps,
        @NotNull Set<Allergen> extraAllergens,
        @Size(max = 500) @Schema(nullable = true) String storage,
        @Schema(nullable = true) BigDecimal maxStorageCelsius,
        @Schema(nullable = true) BigDecimal minCoreCelsius,
        @Min(1) @Max(60) @Schema(nullable = true) Integer shelfLifeDays,
        @Size(max = 500) @Schema(nullable = true) String reheating,
        @Size(max = 500) @Schema(nullable = true) String mediaUrl,
        boolean shared,
        @NotNull @Valid SourceInput source) {}
