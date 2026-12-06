package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.PublishedRecipeLineView;
import com.poshanai.catalogue.PublishedRecipeView;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.nutrition.NutritionResult;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Turns published recipes into what families see. Loads everything for a whole list in a few queries. */
@Component
@RequiredArgsConstructor
public class PublishedRecipeViews {

    private final IngredientRepository ingredientRepository;
    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final RecipeNutrition recipeNutrition;
    private final RecipeRepository recipeRepository;

    public List<RecipeCardView> cards(Collection<Recipe> recipes) {
        Map<UUID, IngredientComposition> compositions = compositionsFor(recipes);
        Map<UUID, String> parents = parentNames(recipes);
        return recipes.stream()
                .map(recipe -> {
                    NutritionResult nutrition = recipeNutrition.of(recipe, compositions);
                    return new RecipeCardView(
                            recipe.getId(),
                            recipe.getName(),
                            recipe.getKind(),
                            recipe.getCuisine(),
                            recipe.getDifficulty(),
                            recipe.totalMinutes(),
                            recipe.getServings(),
                            recipe.getDietTags().stream().sorted().toList(),
                            nutrition.perServing().kcal(),
                            nutrition.approximate(),
                            parentNameOf(recipe, parents));
                })
                .toList();
    }

    public PublishedRecipeView detail(Recipe recipe) {
        Map<UUID, IngredientComposition> compositions = compositionsFor(List.of(recipe));
        Map<UUID, Ingredient> ingredients = ingredientRepository.findAllByIdIn(idsOf(List.of(recipe))).stream()
                .collect(Collectors.toMap(Ingredient::getId, ingredient -> ingredient));
        Set<Allergen> allergens = new TreeSet<>();
        List<PublishedRecipeLineView> lines = recipe.getLines().stream()
                .map(line -> {
                    Ingredient ingredient = ingredients.get(line.getIngredientId());
                    allergens.addAll(ingredient.getAllergens());
                    return new PublishedRecipeLineView(
                            ingredient.getName(), line.getQuantityG(), line.isQuantityEstimated(), line.getNote());
                })
                .toList();
        return new PublishedRecipeView(
                recipe.getId(),
                recipe.getName(),
                recipe.getDescription(),
                recipe.getCuisine(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getDifficulty(),
                recipe.getServings(),
                recipe.getDietTags().stream().sorted().toList(),
                recipe.getAttributeOptionIds().stream().sorted().toList(),
                lines,
                List.copyOf(recipe.getSteps()),
                List.copyOf(allergens),
                recipeNutrition.of(recipe, compositions),
                parentNameOf(recipe, parentNames(List.of(recipe))));
    }

    /** The parent's name for an adapted recipe, or null for a catalogue recipe (an immutable map cannot be asked for null). */
    private static String parentNameOf(Recipe recipe, Map<UUID, String> parents) {
        return recipe.getParentRecipeId() == null ? null : parents.get(recipe.getParentRecipeId());
    }

    /** Names of the catalogue recipes that the given adapted recipes were made from, by the parent's id. */
    private Map<UUID, String> parentNames(Collection<Recipe> recipes) {
        Set<UUID> parentIds = recipes.stream()
                .map(Recipe::getParentRecipeId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        if (parentIds.isEmpty()) {
            return Map.of();
        }
        return recipeRepository.findAllByIdIn(parentIds).stream()
                .collect(Collectors.toMap(Recipe::getId, Recipe::getName));
    }

    private Map<UUID, IngredientComposition> compositionsFor(Collection<Recipe> recipes) {
        Set<UUID> ids = idsOf(recipes);
        if (ids.isEmpty()) {
            return new HashMap<>();
        }
        return ingredientCompositionRepository.findAllByIngredientIdIn(ids).stream()
                .collect(Collectors.toMap(IngredientComposition::getIngredientId, composition -> composition));
    }

    private static Set<UUID> idsOf(Collection<Recipe> recipes) {
        return recipes.stream()
                .flatMap(recipe -> recipe.getLines().stream())
                .map(RecipeLine::getIngredientId)
                .collect(Collectors.toSet());
    }
}
