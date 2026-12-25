package com.poshanai.fulfilment;

import com.poshanai.catalogue.Allergen;
import com.poshanai.offering.MealCategory;
import java.util.Set;

public record BoxMealView(
        String code, String name, MealCategory category, Set<Allergen> allergens, boolean packed, boolean held) {}
