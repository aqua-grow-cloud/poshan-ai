package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietClass;
import com.poshanai.catalogue.PurchaseChannel;
import java.util.Set;

/** What an import says about an ingredient, apart from its composition. */
public record IngredientData(
        String key,
        String name,
        String germanShelfName,
        PurchaseChannel purchaseChannel,
        String groceryCategory,
        DietClass dietClass,
        Set<Allergen> allergens) {}
