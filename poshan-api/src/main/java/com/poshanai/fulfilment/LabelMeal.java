package com.poshanai.fulfilment;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public record LabelMeal(
        String code,
        String name,
        int portionG,
        List<String> ingredients,
        Set<Allergen> allergens,
        Set<DietTag> diets,
        LocalDate useBy,
        @Schema(nullable = true) String storage,
        @Schema(nullable = true) String reheating) {}
