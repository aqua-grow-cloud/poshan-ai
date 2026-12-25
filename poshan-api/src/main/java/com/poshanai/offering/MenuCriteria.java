package com.poshanai.offering;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import java.util.Set;
import java.util.UUID;

/** What a visitor filters by; null or empty means any. */
public record MenuCriteria(
        String text,
        MealCategory category,
        DietTag diet,
        String cuisine,
        Set<Allergen> without,
        Integer maxKcal,
        Integer maxMinutes,
        UUID nutritionistId) {}
