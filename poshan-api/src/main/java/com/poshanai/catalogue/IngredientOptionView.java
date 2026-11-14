package com.poshanai.catalogue;

import java.util.UUID;

/** An ingredient as a family member picks it, for example to exclude it: just an id and a name. */
public record IngredientOptionView(UUID id, String name) {}
