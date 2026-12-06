package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.CatalogueFile;
import com.poshanai.catalogue.ReviewStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Applies the recipes of an import file. Runs after the ingredients, which it refers to by key. */
@Component
@RequiredArgsConstructor
public class RecipeImporter {

    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;

    /** Recipes the file may not touch: already reviewed or published, and different from what the file says. */
    public List<String> conflicts(List<CatalogueFile.RecipeEntry> entries) {
        List<String> problems = new ArrayList<>();
        if (entries.isEmpty()) {
            return problems;
        }
        Map<String, UUID> ingredientIds = ingredientIdsUsedBy(entries);
        Map<String, CatalogueFile.RecipeEntry> entryByKey = new HashMap<>();
        entries.forEach(entry -> entryByKey.put(entry.key(), entry));
        recipeRepository
                .findAllByImportKeyIn(
                        entries.stream().map(CatalogueFile.RecipeEntry::key).toList())
                .forEach(existing -> {
                    CatalogueFile.RecipeEntry entry = entryByKey.get(existing.getImportKey());
                    if (existing.getStatus() != ReviewStatus.DRAFT && changed(existing, entry, ingredientIds)) {
                        problems.add("Recipe '" + existing.getImportKey() + "' is " + existing.getStatus()
                                + ". Send it back to draft before importing a change.");
                    }
                });
        return problems;
    }

    /** Keys of the ingredients that recipes use but the file does not define itself. */
    public Set<String> referencedOutsideFile(CatalogueFile file) {
        Set<String> inFile = new HashSet<>();
        file.ingredients().forEach(ingredient -> inFile.add(ingredient.key()));
        Set<String> outside = new HashSet<>();
        file.recipes()
                .forEach(recipe -> recipe.ingredients().forEach(line -> {
                    if (!inFile.contains(line.ingredientKey())) {
                        outside.add(line.ingredientKey());
                    }
                }));
        return outside;
    }

    public ImportCounts apply(
            List<CatalogueFile.RecipeEntry> entries,
            Map<String, UUID> categoryIds,
            Map<String, Set<UUID>> optionIdsByRecipe,
            Instant now) {
        if (entries.isEmpty()) {
            return new ImportCounts(0, 0);
        }
        Map<String, UUID> ingredientIds = ingredientIdsUsedBy(entries);
        Map<String, Recipe> existingByKey = new HashMap<>();
        recipeRepository
                .findAllByImportKeyIn(
                        entries.stream().map(CatalogueFile.RecipeEntry::key).toList())
                .forEach(recipe -> existingByKey.put(recipe.getImportKey(), recipe));

        int created = 0;
        int updated = 0;
        for (CatalogueFile.RecipeEntry entry : entries) {
            RecipeData data = toData(entry, ingredientIds);
            Recipe recipe = existingByKey.get(entry.key());
            Set<UUID> categories = new HashSet<>();
            entry.categories().forEach(key -> categories.add(categoryIds.get(key)));
            Set<UUID> options = optionIdsByRecipe.getOrDefault(entry.key(), Set.of());
            if (recipe != null && recipe.getStatus() != ReviewStatus.DRAFT) {
                // Content is identical to what is stored (conflicts were ruled out before). Classifying is not
                // reviewed content, so the categories and attribute values are still applied.
                recipe.classifyAs(categories, now);
                recipe.describeAs(options, now);
                continue;
            }
            if (recipe == null) {
                recipe = Recipe.draft(data, now);
                recipe.classifyAs(categories, now);
                recipe.describeAs(options, now);
                recipeRepository.save(recipe);
                created++;
            } else {
                recipe.rewriteDraft(data, now);
                recipe.classifyAs(categories, now);
                recipe.describeAs(options, now);
                updated++;
            }
        }
        return new ImportCounts(created, updated);
    }

    private Map<String, UUID> ingredientIdsUsedBy(List<CatalogueFile.RecipeEntry> entries) {
        Set<String> wantedKeys = new HashSet<>();
        entries.forEach(recipe -> recipe.ingredients().forEach(line -> wantedKeys.add(line.ingredientKey())));
        Map<String, UUID> ids = new HashMap<>();
        if (!wantedKeys.isEmpty()) {
            ingredientRepository
                    .findAllByImportKeyIn(wantedKeys)
                    .forEach(ingredient -> ids.put(ingredient.getImportKey(), ingredient.getId()));
        }
        return ids;
    }

    /** A line that names an ingredient not in the catalogue yet can only mean the recipe is different. */
    private static boolean changed(Recipe existing, CatalogueFile.RecipeEntry entry, Map<String, UUID> ingredientIds) {
        boolean allKnown =
                entry.ingredients().stream().allMatch(line -> ingredientIds.containsKey(line.ingredientKey()));
        return !allKnown || !existing.matches(toData(entry, ingredientIds));
    }

    private static RecipeData toData(CatalogueFile.RecipeEntry entry, Map<String, UUID> ingredientIds) {
        List<RecipeLine> lines = entry.ingredients().stream()
                .map(line -> new RecipeLine(
                        ingredientIds.get(line.ingredientKey()), line.quantityG(), line.estimated(), line.note()))
                .toList();
        return new RecipeData(
                entry.key(),
                entry.kind(),
                entry.name().strip(),
                entry.description(),
                entry.cuisine().strip(),
                entry.prepMinutes(),
                entry.cookMinutes(),
                entry.difficulty(),
                entry.servings(),
                entry.sourceVideoRef(),
                lines,
                entry.steps().stream().map(String::strip).toList());
    }
}
