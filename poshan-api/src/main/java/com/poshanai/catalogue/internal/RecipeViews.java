package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.RecipeDetailView;
import com.poshanai.catalogue.RecipeLineView;
import com.poshanai.catalogue.ReviewStatus;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Turns a recipe into what the operator reviews: its lines with ingredient names, and what needs attention. */
@Component
@RequiredArgsConstructor
public class RecipeViews {

    private final IngredientRepository ingredientRepository;
    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final RecipeNutrition recipeNutrition;

    public RecipeDetailView detail(Recipe recipe) {
        Set<UUID> ingredientIds = new LinkedHashSet<>();
        recipe.getLines().forEach(line -> ingredientIds.add(line.getIngredientId()));
        Map<UUID, Ingredient> ingredients = ingredientRepository.findAllByIdIn(ingredientIds).stream()
                .collect(Collectors.toMap(Ingredient::getId, Function.identity()));
        Map<UUID, IngredientComposition> compositions =
                ingredientCompositionRepository.findAllByIngredientIdIn(ingredientIds).stream()
                        .collect(Collectors.toMap(IngredientComposition::getIngredientId, Function.identity()));

        List<RecipeLineView> lines = recipe.getLines().stream()
                .map(line -> {
                    Ingredient ingredient = ingredients.get(line.getIngredientId());
                    return new RecipeLineView(
                            ingredient.getId(),
                            ingredient.getName(),
                            ingredient.getStatus(),
                            line.getQuantityG(),
                            line.isQuantityEstimated(),
                            line.getNote());
                })
                .toList();

        return new RecipeDetailView(
                recipe.getId(),
                recipe.getImportKey(),
                recipe.getKind(),
                recipe.getName(),
                recipe.getDescription(),
                recipe.getCuisine(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getDifficulty(),
                recipe.getServings(),
                recipe.getStatus(),
                recipe.getSourceVideoRef(),
                recipe.getDietTags().stream().sorted().toList(),
                recipe.getCategoryIds().stream().sorted().toList(),
                recipe.getAttributeOptionIds().stream().sorted().toList(),
                lines,
                List.copyOf(recipe.getSteps()),
                recipeNutrition.of(recipe, compositions),
                warnings(recipe, ingredients, compositions));
    }

    private static List<String> warnings(
            Recipe recipe, Map<UUID, Ingredient> ingredients, Map<UUID, IngredientComposition> compositions) {
        List<String> warnings = new ArrayList<>();
        for (UUID ingredientId : new LinkedHashSet<>(
                recipe.getLines().stream().map(RecipeLine::getIngredientId).toList())) {
            Ingredient ingredient = ingredients.get(ingredientId);
            if (recipe.getStatus() != ReviewStatus.PUBLISHED && ingredient.getStatus() != ReviewStatus.PUBLISHED) {
                warnings.add("Ingredient '" + ingredient.getName() + "' is " + ingredient.getStatus()
                        + ", so this recipe cannot be published yet.");
            }
            IngredientComposition composition = compositions.get(ingredientId);
            if (composition == null) {
                warnings.add("Ingredient '" + ingredient.getName() + "' has no composition data.");
            } else if (composition.isMissingAnyValue()) {
                warnings.add("Ingredient '" + ingredient.getName() + "' lacks some composition values.");
            }
        }
        recipe.getLines().stream()
                .filter(RecipeLine::isQuantityEstimated)
                .map(line -> ingredients.get(line.getIngredientId()).getName())
                .distinct()
                .forEach(name -> warnings.add("The amount of '" + name + "' is an estimate."));
        return warnings;
    }
}
