package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Values per 100 g with where they come from. A null value means the data is missing. */
public record CompositionView(
        String sourceName,
        String sourceVersion,
        String sourceRecordRef,
        @Schema(nullable = true) BigDecimal kcal,
        @Schema(nullable = true) BigDecimal proteinG,
        @Schema(nullable = true) BigDecimal carbsG,
        @Schema(nullable = true) BigDecimal fatG,
        @Schema(nullable = true) BigDecimal fibreG) {}
