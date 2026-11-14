package com.poshanai.nutrition;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Nutrient amounts in kcal and grams. A null amount means "cannot be computed: data is missing". */
public record Nutrients(
        @Schema(nullable = true) BigDecimal kcal,
        @Schema(nullable = true) BigDecimal proteinG,
        @Schema(nullable = true) BigDecimal carbsG,
        @Schema(nullable = true) BigDecimal fatG,
        @Schema(nullable = true) BigDecimal fibreG) {}
