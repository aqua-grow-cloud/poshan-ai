package com.poshanai.fulfilment;

import com.poshanai.offering.MealCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** @param maxPortions null when only the daily total counts */
@Embeddable
public record CategoryLimit(
        @NotNull @Enumerated(EnumType.STRING) @Column(nullable = false)
        MealCategory category,

        @Min(0) @Max(100_000) @Column(name = "max_portions") @Schema(nullable = true)
        Integer maxPortions) {}
