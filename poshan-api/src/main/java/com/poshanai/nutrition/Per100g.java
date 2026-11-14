package com.poshanai.nutrition;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * Composition of an ingredient per 100 g. A null value means the data is missing; it is never zero. Energy is
 * not part of it: calories are always calculated from the macros (see {@link NutritionService}).
 */
public record Per100g(
        @Schema(nullable = true) BigDecimal proteinG,
        @Schema(nullable = true) BigDecimal carbsG,
        @Schema(nullable = true) BigDecimal fatG,
        @Schema(nullable = true) BigDecimal fibreG) {

    /** An ingredient with no composition record at all: every value is missing. */
    public static final Per100g UNKNOWN = new Per100g(null, null, null, null);

    BigDecimal valueOf(Nutrient nutrient) {
        return switch (nutrient) {
            case PROTEIN -> proteinG;
            case CARBS -> carbsG;
            case FAT -> fatG;
            case FIBRE -> fibreG;
            case KCAL -> throw new IllegalArgumentException("Energy is calculated, not looked up.");
        };
    }
}
