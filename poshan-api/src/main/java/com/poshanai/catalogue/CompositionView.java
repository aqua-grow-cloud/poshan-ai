package com.poshanai.catalogue;

import java.math.BigDecimal;

/** Values per 100 g with where they come from. A null value means the data is missing. */
public record CompositionView(
        String sourceName,
        String sourceVersion,
        String sourceRecordRef,
        BigDecimal kcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fibreG) {}
