package com.poshanai.catalogue;

import java.util.List;
import java.util.UUID;

public record IngredientDetailView(
        UUID id,
        String key,
        String name,
        String germanShelfName,
        PurchaseChannel purchaseChannel,
        String groceryCategory,
        DietClass dietClass,
        ReviewStatus status,
        List<Allergen> allergens,
        CompositionView composition,
        List<String> warnings) {}
