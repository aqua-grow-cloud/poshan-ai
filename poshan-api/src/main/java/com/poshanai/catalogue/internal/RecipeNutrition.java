package com.poshanai.catalogue.internal;

import com.poshanai.nutrition.IngredientAmount;
import com.poshanai.nutrition.NutritionResult;
import com.poshanai.nutrition.NutritionService;
import com.poshanai.nutrition.Per100g;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Gathers a recipe's grams and its ingredients' composition and hands them to the nutrition engine. The
 * engine does the arithmetic; this class only fetches and translates.
 */
@Component
@RequiredArgsConstructor
public class RecipeNutrition {

    private final NutritionService nutritionService;

    public NutritionResult of(Recipe recipe, Map<UUID, IngredientComposition> compositions) {
        List<IngredientAmount> amounts = recipe.getLines().stream()
                .map(line -> new IngredientAmount(
                        line.getQuantityG(),
                        line.isQuantityEstimated(),
                        per100g(compositions.get(line.getIngredientId()))))
                .toList();
        return nutritionService.compute(amounts, recipe.getServings());
    }

    private static Per100g per100g(IngredientComposition composition) {
        return composition == null
                ? Per100g.UNKNOWN
                : new Per100g(
                        composition.getKcal(),
                        composition.getProteinG(),
                        composition.getCarbsG(),
                        composition.getFatG(),
                        composition.getFibreG());
    }
}
