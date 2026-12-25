package com.poshanai.offering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** @param removedMost when nothing was found: the filter that removed the most */
public record MenuMealsView(
        List<MealOffer> meals, @Schema(nullable = true) String removedMost) {}
