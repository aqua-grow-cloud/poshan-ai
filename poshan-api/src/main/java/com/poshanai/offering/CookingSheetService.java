package com.poshanai.offering;

import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.catalogue.IngredientFactsService;
import com.poshanai.offering.internal.Meal;
import com.poshanai.offering.internal.MealRepository;
import com.poshanai.offering.internal.RecipeAnalyser;
import com.poshanai.offering.internal.RecipeAnalysis;
import com.poshanai.offering.internal.RecipeVersion;
import com.poshanai.offering.internal.RecipeVersionRepository;
import com.poshanai.offering.internal.VersionLine;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Recipes for the kitchens that cook them. Checks no permission: the caller knows who may cook what. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CookingSheetService {

    private final MealRepository mealRepository;
    private final RecipeVersionRepository recipeVersionRepository;
    private final RecipeAnalyser recipeAnalyser;
    private final IngredientFactsService ingredientFactsService;

    @Transactional(readOnly = true)
    public CookingSheet of(UUID mealId, UUID recipeVersionId) {
        Meal meal = mealRepository.findById(mealId).orElseThrow();
        RecipeVersion version =
                recipeVersionRepository.findById(recipeVersionId).orElseThrow();
        RecipeAnalysis analysis = recipeAnalyser.analyse(version, meal.getPortionG(), meal.getMarket());
        return new CookingSheet(
                version.getName(),
                version.getCuisine(),
                meal.getPortionG(),
                meal.getPackaging(),
                meal.getUseByDays(),
                List.copyOf(version.getSteps()),
                version.getStorage(),
                version.getMaxStorageCelsius(),
                version.getMinCoreCelsius(),
                version.getReheating(),
                analysis.allergens(),
                analysis.diets(),
                needs(version, meal.getPortionG()));
    }

    private List<IngredientNeed> needs(RecipeVersion version, int portionG) {
        BigDecimal wholeRecipeG = BigDecimal.valueOf((long) version.getServings() * version.getServingSizeG());
        Map<UUID, BigDecimal> grams = new LinkedHashMap<>();
        for (VersionLine line : version.getLines()) {
            BigDecimal gross = recipeAnalyser
                    .grossGrams(line)
                    .orElseThrow(() -> new IllegalStateException("A published recipe has a line without a weight"));
            grams.merge(
                    line.getIngredientId(),
                    gross.multiply(BigDecimal.valueOf(portionG)).divide(wholeRecipeG, MathContext.DECIMAL64),
                    BigDecimal::add);
        }
        Map<UUID, IngredientFacts> facts = ingredientFactsService.of(grams.keySet());
        return grams.entrySet().stream()
                .map(need -> new IngredientNeed(
                        need.getKey(), facts.get(need.getKey()).name(), need.getValue()))
                .toList();
    }
}
