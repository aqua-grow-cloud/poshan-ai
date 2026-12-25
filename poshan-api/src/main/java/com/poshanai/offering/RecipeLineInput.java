package com.poshanai.offering;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** @param quantity as bought; {@code lossPercent} of it is peel, bone and the like */
public record RecipeLineInput(
        @NotNull UUID ingredientId,
        @NotNull @Positive BigDecimal quantity,
        @NotNull QuantityUnit unit,
        @Min(0) @Max(99) int lossPercent,
        @Size(max = 200) @Schema(nullable = true) String note) {}
