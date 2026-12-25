package com.poshanai.ordering;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Meals that were already ordered will not come. */
public record MealsCancelled(
        UUID eventId, UUID userId, Set<UUID> customerMealIds, List<String> meals, MealReason reason) {}
