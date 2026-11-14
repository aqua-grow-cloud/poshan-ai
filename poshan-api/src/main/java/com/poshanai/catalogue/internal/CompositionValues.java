package com.poshanai.catalogue.internal;

import java.math.BigDecimal;
import java.util.UUID;

/** Composition per 100 g as an import states it. */
public record CompositionValues(
        UUID sourceId,
        String sourceRecordRef,
        BigDecimal kcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fibreG) {}
