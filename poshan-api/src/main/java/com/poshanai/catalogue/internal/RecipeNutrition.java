package com.poshanai.catalogue.internal;

import com.poshanai.nutrition.IngredientAmount;
import com.poshanai.nutrition.NutritionResult;
import com.poshanai.nutrition.NutritionService;
import com.poshanai.nutrition.Per100g;
import java.math.BigDecimal;
import java.math.MathContext;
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
        return ofLines(recipe.getLines(), recipe.getServings(), compositions);
    }

    /** The same for lines that are not (yet) a recipe, for example an adaptation that has not been saved. */
    public NutritionResult ofLines(
            List<RecipeLine> lines, int servings, Map<UUID, IngredientComposition> compositions) {
        List<IngredientAmount> amounts = lines.stream()
                .map(line -> new IngredientAmount(
                        line.getQuantityG(),
                        line.isQuantityEstimated(),
                        per100g(compositions.get(line.getIngredientId()))))
                .toList();
        return nutritionService.compute(amounts, servings);
    }

    /**
     * What eating one serving of each of these recipes comes to (a recipe listed twice counts twice). Every
     * ingredient amount is divided by its recipe's servings and the engine adds the lot up once, so the total is
     * rounded once at the end rather than from already rounded per-serving figures.
     */
    public NutritionResult oneServingOfEach(List<Recipe> recipes, Map<UUID, IngredientComposition> compositions) {
        List<IngredientAmount> amounts = recipes.stream()
                .flatMap(recipe -> recipe.getLines().stream()
                        .map(line -> new IngredientAmount(
                                line.getQuantityG()
                                        .divide(BigDecimal.valueOf(recipe.getServings()), MathContext.DECIMAL128),
                                line.isQuantityEstimated(),
                                per100g(compositions.get(line.getIngredientId())))))
                .toList();
        return nutritionService.compute(amounts, 1);
    }

    private static Per100g per100g(IngredientComposition composition) {
        return composition == null
                ? Per100g.UNKNOWN
                : new Per100g(
                        composition.getProteinG(),
                        composition.getCarbsG(),
                        composition.getFatG(),
                        composition.getFibreG());
    }
}
