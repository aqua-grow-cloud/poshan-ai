package com.poshanai.catalogue;

import java.util.UUID;

public record IngredientSummaryView(UUID id, String key, String name, ReviewStatus status, DietClass dietClass) {}
