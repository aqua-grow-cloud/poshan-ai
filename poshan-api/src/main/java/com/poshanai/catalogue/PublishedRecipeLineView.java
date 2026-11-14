package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

public record PublishedRecipeLineView(
        String ingredientName,
        BigDecimal quantityG,
        boolean quantityEstimated,
        @Schema(nullable = true) String note) {}
