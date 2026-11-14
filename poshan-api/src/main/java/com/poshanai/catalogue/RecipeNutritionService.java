package com.poshanai.catalogue;

import com.poshanai.catalogue.internal.IngredientComposition;
import com.poshanai.catalogue.internal.IngredientCompositionRepository;
import com.poshanai.catalogue.internal.Recipe;
import com.poshanai.catalogue.internal.RecipeLine;
import com.poshanai.catalogue.internal.RecipeNutrition;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.nutrition.NutritionResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nutrition of several recipes together, for other modules such as meal planning. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RecipeNutritionService {

    private final RecipeRepository recipeRepository;
    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final RecipeNutrition recipeNutrition;

    /**
     * What one serving of each listed recipe comes to in total; a recipe listed twice counts twice. Only published
     * recipes are counted; the caller lists published ones.
     */
    @Transactional(readOnly = true)
    public NutritionResult oneServingOfEach(List<UUID> recipeIds) {
        Map<UUID, Recipe> byId = recipeRepository.findAllByIdIn(Set.copyOf(recipeIds)).stream()
                .collect(Collectors.toMap(Recipe::getId, Function.identity()));
        List<Recipe> recipes = recipeIds.stream()
                .map(byId::get)
                .filter(java.util.Objects::nonNull)
                .toList();
        Set<UUID> ingredientIds = recipes.stream()
                .flatMap(recipe -> recipe.getLines().stream())
                .map(RecipeLine::getIngredientId)
                .collect(Collectors.toSet());
        Map<UUID, IngredientComposition> compositions = ingredientIds.isEmpty()
                ? Map.of()
                : ingredientCompositionRepository.findAllByIngredientIdIn(ingredientIds).stream()
                        .collect(Collectors.toMap(IngredientComposition::getIngredientId, Function.identity()));
        return recipeNutrition.oneServingOfEach(recipes, compositions);
    }
}
