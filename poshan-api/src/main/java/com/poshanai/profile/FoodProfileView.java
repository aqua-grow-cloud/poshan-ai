package com.poshanai.profile;

import com.poshanai.catalogue.IngredientOptionView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * A person's food preferences. A person who has not saved any gets the defaults: any diet, no limit, nothing
 * excluded.
 */
public record FoodProfileView(
        Diet diet,
        @Schema(nullable = true) Integer maxCookingMinutes,
        List<String> cuisines,
        List<IngredientOptionView> excludedIngredients) {

    public static FoodProfileView defaults() {
        return new FoodProfileView(Diet.ANY, null, List.of(), List.of());
    }
}
