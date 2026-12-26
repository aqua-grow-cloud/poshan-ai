package com.poshanai.offering;

import com.poshanai.partner.NutritionistView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import java.util.UUID;

/**
 * One item as a reviewer reads it. Exactly one of recipe, plan and reference is there.
 *
 * @param names the ingredients of a recipe or the meals of a plan by id
 */
public record ReviewSheetView(
        ContentKind kind,
        UUID id,
        String title,
        NutritionistView author,
        @Schema(nullable = true) RecipeVersionView recipe,
        @Schema(nullable = true) PlanVersionView plan,
        @Schema(nullable = true) ReferenceView reference,
        Map<UUID, String> names) {}
