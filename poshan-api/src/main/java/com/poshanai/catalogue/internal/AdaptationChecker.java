package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.DietClass;
import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientSwap;
import com.poshanai.catalogue.RecipeCriteria;
import com.poshanai.catalogue.ReviewStatus;
import com.poshanai.platform.InvalidInputException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The rules of adapting a recipe. An ingredient conflicts with a person when it is one they avoid or when it breaks
 * their diet. A set of changes is valid only if it covers exactly the conflicting ingredients, replaces each by a
 * published ingredient that conflicts with nothing, and leaves something to cook. Pure: it looks at what it is given,
 * so it can check what the AI proposed and what a client sends back with the same code.
 */
@Component
public class AdaptationChecker {

    /** The ingredients of the recipe that do not fit the person, each once. */
    public Set<UUID> conflictsIn(Recipe recipe, Map<UUID, Ingredient> ingredients, RecipeCriteria criteria) {
        Set<UUID> conflicting = new HashSet<>();
        for (RecipeLine line : recipe.getLines()) {
            Ingredient ingredient = ingredients.get(line.getIngredientId());
            if (conflicts(ingredient, criteria)) {
                conflicting.add(ingredient.getId());
            }
        }
        return conflicting;
    }

    public boolean conflicts(Ingredient ingredient, RecipeCriteria criteria) {
        return criteria.excludedIngredientIds().contains(ingredient.getId()) || breaksDiet(ingredient, criteria.diet());
    }

    private static boolean breaksDiet(Ingredient ingredient, DietTag diet) {
        if (diet == null) {
            return false;
        }
        return switch (diet) {
            case VEGAN -> ingredient.getDietClass() != DietClass.VEGAN;
            case VEGETARIAN -> ingredient.getDietClass() == DietClass.ANIMAL;
        };
    }

    /** Fails with a plain sentence unless the changes are a valid adaptation of this recipe for this person. */
    public void require(
            Recipe recipe, List<IngredientSwap> swaps, Map<UUID, Ingredient> ingredients, RecipeCriteria criteria) {
        Set<UUID> conflicting = conflictsIn(recipe, ingredients, criteria);
        if (conflicting.isEmpty()) {
            throw new InvalidInputException("This recipe already fits your food preferences.");
        }
        Set<UUID> swapped = new HashSet<>();
        for (IngredientSwap swap : swaps) {
            if (!swapped.add(swap.ingredientId())) {
                throw new InvalidInputException("An ingredient is changed twice.");
            }
        }
        if (!swapped.equals(conflicting)) {
            throw new InvalidInputException("The changes must cover exactly the ingredients that do not fit you.");
        }
        for (IngredientSwap swap : swaps) {
            requireUsable(swap, ingredients, criteria);
        }
        boolean somethingLeft = recipe.getLines().stream()
                .anyMatch(line -> !swapped.contains(line.getIngredientId())
                        || swaps.stream()
                                .anyMatch(swap -> swap.ingredientId().equals(line.getIngredientId())
                                        && swap.replacementIngredientId() != null));
        if (!somethingLeft) {
            throw new InvalidInputException("Nothing would be left of this recipe, so it cannot be adapted.");
        }
    }

    private void requireUsable(IngredientSwap swap, Map<UUID, Ingredient> ingredients, RecipeCriteria criteria) {
        UUID replacementId = swap.replacementIngredientId();
        if (replacementId == null) {
            return;
        }
        Ingredient replacement = ingredients.get(replacementId);
        if (replacement == null || replacement.getStatus() != ReviewStatus.PUBLISHED) {
            throw new InvalidInputException("A replacement is not an available ingredient.");
        }
        if (conflicts(replacement, criteria)) {
            throw new InvalidInputException("A replacement does not fit your food preferences either.");
        }
    }
}
