package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public record IngredientDetailView(
        UUID id,
        String key,
        String name,
        @Schema(nullable = true) String germanShelfName,
        PurchaseChannel purchaseChannel,
        String groceryCategory,
        DietClass dietClass,
        ReviewStatus status,
        List<Allergen> allergens,
        @Schema(nullable = true) CompositionView composition,
        List<String> warnings) {}
