package com.poshanai.offering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record IngredientRequestView(
        UUID id,
        String name,
        String note,
        RequestStatus status,
        @Schema(nullable = true) UUID ingredientId,
        @Schema(nullable = true) String answer) {}
