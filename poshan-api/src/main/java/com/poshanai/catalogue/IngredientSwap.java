package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * One change to a recipe: the ingredient to take out and what to use instead.
 *
 * @param replacementIngredientId a published catalogue ingredient, or null to leave the ingredient out
 */
public record IngredientSwap(
        UUID ingredientId, @Schema(nullable = true) UUID replacementIngredientId) {}
