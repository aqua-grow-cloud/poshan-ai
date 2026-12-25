package com.poshanai.partner;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** How a nutritionist appears next to their content. */
public record NutritionistView(
        UUID organisationId,
        String name,
        @Schema(nullable = true) String title) {}
