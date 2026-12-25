package com.poshanai.offering;

import java.math.BigDecimal;
import java.util.UUID;

/** @param gramsPerPortion as bought, before the allowance for waste */
public record IngredientNeed(UUID ingredientId, String name, BigDecimal gramsPerPortion) {}
