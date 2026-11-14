package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** One ingredient line of a recipe, with the ingredient's own review state. */
public record RecipeLineView(
        UUID ingredientId,
        String ingredientName,
        ReviewStatus ingredientStatus,
        BigDecimal quantityG,
        boolean quantityEstimated,
        @Schema(nullable = true) String note) {}
