package com.poshanai.catalogue;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.internal.AttributeImporter;
import com.poshanai.catalogue.internal.CatalogueFileChecker;
import com.poshanai.catalogue.internal.CategoryImporter;
import com.poshanai.catalogue.internal.ImportCounts;
import com.poshanai.catalogue.internal.IngredientImporter;
import com.poshanai.catalogue.internal.RecipeImporter;
import com.poshanai.identity.AccountView;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads an import file into the catalogue as drafts. The file is applied whole or not at all: if anything is
 * wrong, or would change a reviewed or published item, nothing is written and every problem is reported.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CatalogueImportService {

    private final CatalogueAccessService catalogueAccessService;
    private final CatalogueFileChecker catalogueFileChecker;
    private final IngredientImporter ingredientImporter;
    private final RecipeImporter recipeImporter;
    private final CategoryImporter categoryImporter;
    private final AttributeImporter attributeImporter;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public ImportReport importCatalogue(AccountView caller, CatalogueFile file) {
        catalogueAccessService.requireOperator(caller);

        List<String> problems = new ArrayList<>(catalogueFileChecker.check(
                file,
                ingredientImporter.existingKeys(recipeImporter.referencedOutsideFile(file)),
                categoryImporter.existingKeys(file)));
        problems.addAll(categoryImporter.conflicts(file.categories()));
        AttributeImporter.Resolution attributes = attributeImporter.resolve(file);
        problems.addAll(attributes.problems());
        problems.addAll(ingredientImporter.conflicts(file.ingredients()));
        problems.addAll(recipeImporter.conflicts(file.recipes()));
        if (!problems.isEmpty()) {
            log.warn("Catalogue import refused with {} problem(s)", problems.size());
            return ImportReport.refused(problems);
        }

        var now = clock.instant();
        ImportCounts ingredients = ingredientImporter.apply(file, now);
        var categoryIds = categoryImporter.apply(file, now);
        ImportCounts recipes = recipeImporter.apply(file.recipes(), categoryIds, attributes.optionIdsByRecipe(), now);
        auditService.record(
                AuditAction.CATALOGUE_IMPORTED,
                caller.id(),
                null,
                "catalogue",
                null,
                Map.of(
                        "ingredientsCreated", String.valueOf(ingredients.created()),
                        "ingredientsUpdated", String.valueOf(ingredients.updated()),
                        "recipesCreated", String.valueOf(recipes.created()),
                        "recipesUpdated", String.valueOf(recipes.updated())));
        log.info(
                "Catalogue imported: {} ingredients created, {} updated; {} recipes created, {} updated",
                ingredients.created(),
                ingredients.updated(),
                recipes.created(),
                recipes.updated());
        return ImportReport.applied(ingredients.created(), ingredients.updated(), recipes.created(), recipes.updated());
    }
}
