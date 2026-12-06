package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.CatalogueFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Checks what a single field cannot: keys that repeat, ingredients a recipe names but nobody defines, and
 * composition values that cite a source the file does not declare. Pure: it looks at the file only.
 */
@Component
public class CatalogueFileChecker {

    private static final int MAX_PROBLEMS = 100;

    /**
     * @param ingredientKeysAlreadyInCatalogue keys a recipe may use although the file does not define them
     * @param categoryKeysAlreadyInCatalogue keys of categories a recipe may sit in although the file does not define them
     */
    public List<String> check(
            CatalogueFile file,
            Set<String> ingredientKeysAlreadyInCatalogue,
            Set<String> categoryKeysAlreadyInCatalogue) {
        List<String> problems = new ArrayList<>();

        Map<String, String> parentOfCategory = new HashMap<>();
        for (CatalogueFile.CategoryEntry category : file.categories()) {
            if (parentOfCategory.containsKey(category.key())) {
                problems.add("Category key '" + category.key() + "' appears twice.");
            }
            parentOfCategory.put(category.key(), category.parentKey());
        }
        for (CatalogueFile.CategoryEntry category : file.categories()) {
            if (category.parentKey() != null && !parentOfCategory.containsKey(category.parentKey())) {
                problems.add("Category '" + category.key() + "' has parent '" + category.parentKey()
                        + "', which is not in the file.");
            } else if (inCycle(category.key(), parentOfCategory)) {
                problems.add("Category '" + category.key() + "' is its own ancestor.");
            }
        }

        Set<String> declaredSources = new HashSet<>();
        for (CatalogueFile.SourceEntry source : file.sources()) {
            if (!declaredSources.add(sourceId(source.name(), source.version()))) {
                problems.add("Source '" + source.name() + " " + source.version() + "' appears twice.");
            }
        }

        Set<String> ingredientKeys = new HashSet<>();
        Set<String> ingredientNames = new HashSet<>();
        for (CatalogueFile.IngredientEntry ingredient : file.ingredients()) {
            if (!ingredientKeys.add(ingredient.key())) {
                problems.add("Ingredient key '" + ingredient.key() + "' appears twice.");
            }
            if (!ingredientNames.add(ingredient.name().strip().toLowerCase(Locale.ROOT))) {
                problems.add("Ingredient name '" + ingredient.name() + "' appears twice.");
            }
            CatalogueFile.CompositionEntry composition = ingredient.composition();
            if (composition != null
                    && !declaredSources.contains(sourceId(composition.sourceName(), composition.sourceVersion()))) {
                problems.add("Ingredient '" + ingredient.key() + "' cites source '" + composition.sourceName() + " "
                        + composition.sourceVersion() + "', which the file does not list under sources.");
            }
        }

        Set<String> recipeKeys = new HashSet<>();
        for (CatalogueFile.RecipeEntry recipe : file.recipes()) {
            if (!recipeKeys.add(recipe.key())) {
                problems.add("Recipe key '" + recipe.key() + "' appears twice.");
            }
            if (recipe.kind().needsSteps() && recipe.steps().isEmpty()) {
                problems.add("Recipe '" + recipe.key() + "' is a " + recipe.kind()
                        + " and needs at least one step; only a SNACK_OPTION may have none.");
            }
            for (String categoryKey : recipe.categories()) {
                if (!parentOfCategory.containsKey(categoryKey)
                        && !categoryKeysAlreadyInCatalogue.contains(categoryKey)) {
                    problems.add("Recipe '" + recipe.key() + "' sits in category '" + categoryKey
                            + "', which is neither in the file nor in the catalogue.");
                }
            }
            for (CatalogueFile.RecipeIngredientEntry line : recipe.ingredients()) {
                String ingredientKey = line.ingredientKey();
                if (!ingredientKeys.contains(ingredientKey)
                        && !ingredientKeysAlreadyInCatalogue.contains(ingredientKey)) {
                    problems.add("Recipe '" + recipe.key() + "' uses ingredient '" + ingredientKey
                            + "', which is neither in the file nor in the catalogue.");
                }
            }
        }
        return problems.size() > MAX_PROBLEMS ? problems.subList(0, MAX_PROBLEMS) : problems;
    }

    /** True when walking up from the category comes back to it. A missing parent ends the walk. */
    private static boolean inCycle(String key, Map<String, String> parentOf) {
        String current = parentOf.get(key);
        for (int steps = 0; current != null && steps <= parentOf.size(); steps++) {
            if (current.equals(key)) {
                return true;
            }
            current = parentOf.get(current);
        }
        return false;
    }

    public static String sourceId(String name, String version) {
        return name.strip() + "\u0000" + version.strip();
    }
}
