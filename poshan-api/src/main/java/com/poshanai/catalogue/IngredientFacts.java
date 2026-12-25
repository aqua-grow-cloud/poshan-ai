package com.poshanai.catalogue;

import com.poshanai.nutrition.Per100g;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** What other modules need to know about an ingredient to calculate with it. */
public record IngredientFacts(
        UUID id,
        String name,
        boolean published,
        DietClass dietClass,
        Set<Allergen> allergens,
        Per100g per100g,
        String dataSource,
        Instant changedAt) {}
