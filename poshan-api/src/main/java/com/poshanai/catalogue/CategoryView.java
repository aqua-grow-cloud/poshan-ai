package com.poshanai.catalogue;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * One category of the tree, flat: the client builds the tree from {@code parentId}.
 *
 * @param recipeCount recipes in this category or anywhere below it (published ones for families, all for the operator)
 */
public record CategoryView(
        UUID id, String name, @Schema(nullable = true) UUID parentId, int recipeCount) {}
