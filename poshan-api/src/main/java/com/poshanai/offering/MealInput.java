package com.poshanai.offering;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

public record MealInput(
        @NotNull MealCategory category,
        @Min(1) @Max(3000) int portionG,
        @NotBlank @Size(max = 100) String packaging,
        @Min(1) @Max(60) int useByDays,
        @Min(1) @Max(10_000_000) int priceCents,
        @NotNull @DecimalMin("0") BigDecimal taxPercent,
        @NotNull Set<UUID> kitchenIds) {}
