package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.CatalogueFile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Checks what a single field cannot: keys that repeat, ingredients a recipe names but nobody defines, and
 * composition values that cite a source the file does not declare. Pure: it looks at the file only.
 */
@Component
public class CatalogueFileChecker {

    private static final int MAX_PROBLEMS = 100;

    /** @param ingredientKeysAlreadyInCatalogue keys a recipe may use although the file does not define them */
    public List<String> check(CatalogueFile file, Set<String> ingredientKeysAlreadyInCatalogue) {
        List<String> problems = new ArrayList<>();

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

    public static String sourceId(String name, String version) {
        return name.strip() + "\u0000" + version.strip();
    }
}
