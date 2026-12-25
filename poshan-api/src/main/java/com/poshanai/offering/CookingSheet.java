package com.poshanai.offering;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** What a kitchen needs to know to cook one meal, from the recipe version it was sold with. */
public record CookingSheet(
        String name,
        String cuisine,
        int portionG,
        String packaging,
        int useByDays,
        List<String> steps,
        @Schema(nullable = true) String storage,
        @Schema(nullable = true) BigDecimal maxStorageCelsius,
        @Schema(nullable = true) BigDecimal minCoreCelsius,
        @Schema(nullable = true) String reheating,
        Set<Allergen> allergens,
        Set<DietTag> diets,
        List<IngredientNeed> needs) {}
