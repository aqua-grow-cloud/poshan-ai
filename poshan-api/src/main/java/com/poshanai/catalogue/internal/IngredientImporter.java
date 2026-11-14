package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.CatalogueFile;
import com.poshanai.catalogue.ReviewStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Applies the sources, ingredients and composition values of an import file. */
@Component
@RequiredArgsConstructor
public class IngredientImporter {

    private final IngredientRepository ingredientRepository;
    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final CompositionSourceRepository compositionSourceRepository;

    public Set<String> existingKeys(Collection<String> keys) {
        if (keys.isEmpty()) {
            return Set.of();
        }
        return ingredientRepository.findAllByImportKeyIn(keys).stream()
                .map(Ingredient::getImportKey)
                .collect(Collectors.toSet());
    }

    /** Ingredients the file may not touch: already reviewed or published, or whose name another ingredient holds. */
    public List<String> conflicts(List<CatalogueFile.IngredientEntry> entries) {
        List<String> problems = new ArrayList<>();
        if (entries.isEmpty()) {
            return problems;
        }
        Map<String, Ingredient> existingByKey = new HashMap<>();
        ingredientRepository
                .findAllByImportKeyIn(
                        entries.stream().map(CatalogueFile.IngredientEntry::key).toList())
                .forEach(ingredient -> existingByKey.put(ingredient.getImportKey(), ingredient));
        for (CatalogueFile.IngredientEntry entry : entries) {
            Ingredient existing = existingByKey.get(entry.key());
            if (existing != null && existing.getStatus() != ReviewStatus.DRAFT && changed(existing, entry)) {
                problems.add("Ingredient '" + entry.key() + "' is " + existing.getStatus()
                        + ". Send it back to draft before importing a change.");
            }
        }
        ingredientRepository
                .findAllByLowerCaseNameIn(entries.stream()
                        .map(entry -> entry.name().strip().toLowerCase(Locale.ROOT))
                        .toList())
                .forEach(holder -> entries.stream()
                        .filter(entry -> entry.name().strip().equalsIgnoreCase(holder.getName())
                                && !entry.key().equals(holder.getImportKey()))
                        .forEach(entry -> problems.add("Ingredient '" + entry.key() + "' wants the name '"
                                + entry.name() + "', which ingredient '" + holder.getImportKey() + "' already has.")));
        return problems;
    }

    public ImportCounts apply(CatalogueFile file, Instant now) {
        Map<String, UUID> sourceIds = registerSources(file, now);
        Map<String, Ingredient> existingByKey = new HashMap<>();
        if (!file.ingredients().isEmpty()) {
            ingredientRepository
                    .findAllByImportKeyIn(file.ingredients().stream()
                            .map(CatalogueFile.IngredientEntry::key)
                            .toList())
                    .forEach(ingredient -> existingByKey.put(ingredient.getImportKey(), ingredient));
        }
        int created = 0;
        int updated = 0;
        for (CatalogueFile.IngredientEntry entry : file.ingredients()) {
            IngredientData data = toData(entry);
            Ingredient ingredient = existingByKey.get(entry.key());
            if (ingredient != null && ingredient.getStatus() != ReviewStatus.DRAFT) {
                continue; // identical to what is stored (conflicts were ruled out before): nothing to do
            }
            if (ingredient == null) {
                ingredient = ingredientRepository.save(Ingredient.draft(data, now));
                created++;
            } else {
                ingredient.rewriteDraft(data, now);
                updated++;
            }
            if (entry.composition() != null) {
                storeComposition(ingredient.getId(), entry.composition(), sourceIds, now);
            }
        }
        return new ImportCounts(created, updated);
    }

    private boolean changed(Ingredient existing, CatalogueFile.IngredientEntry entry) {
        if (!existing.matches(toData(entry))) {
            return true;
        }
        var stored = ingredientCompositionRepository.findByIngredientId(existing.getId());
        CatalogueFile.CompositionEntry wanted = entry.composition();
        if (wanted == null || stored.isEmpty()) {
            return wanted != null || stored.isPresent();
        }
        return compositionSourceRepository
                .findByNameAndVersion(
                        wanted.sourceName().strip(), wanted.sourceVersion().strip())
                .map(source -> !stored.get().matches(toValues(wanted, source.getId())))
                .orElse(true);
    }

    private Map<String, UUID> registerSources(CatalogueFile file, Instant now) {
        Map<String, UUID> ids = new HashMap<>();
        for (CatalogueFile.SourceEntry entry : file.sources()) {
            CompositionSource source = compositionSourceRepository
                    .findByNameAndVersion(entry.name().strip(), entry.version().strip())
                    .orElseGet(() -> compositionSourceRepository.save(CompositionSource.registered(
                            entry.name().strip(), entry.version().strip(), entry.licence(), now)));
            ids.put(CatalogueFileChecker.sourceId(entry.name(), entry.version()), source.getId());
        }
        return ids;
    }

    private void storeComposition(
            UUID ingredientId, CatalogueFile.CompositionEntry entry, Map<String, UUID> sourceIds, Instant now) {
        CompositionValues values = toValues(
                entry, sourceIds.get(CatalogueFileChecker.sourceId(entry.sourceName(), entry.sourceVersion())));
        ingredientCompositionRepository
                .findByIngredientId(ingredientId)
                .ifPresentOrElse(
                        composition -> composition.replaceWith(values, now),
                        () -> ingredientCompositionRepository.save(
                                IngredientComposition.of(ingredientId, values, now)));
    }

    private static CompositionValues toValues(CatalogueFile.CompositionEntry entry, UUID sourceId) {
        return new CompositionValues(
                sourceId,
                entry.sourceRecordRef(),
                entry.kcal(),
                entry.proteinG(),
                entry.carbsG(),
                entry.fatG(),
                entry.fibreG());
    }

    private static IngredientData toData(CatalogueFile.IngredientEntry entry) {
        Set<com.poshanai.catalogue.Allergen> allergens = entry.allergens().isEmpty()
                ? EnumSet.noneOf(com.poshanai.catalogue.Allergen.class)
                : EnumSet.copyOf(entry.allergens());
        return new IngredientData(
                entry.key(),
                entry.name().strip(),
                entry.germanShelfName() == null ? null : entry.germanShelfName().strip(),
                entry.purchaseChannel(),
                entry.groceryCategory().strip(),
                entry.dietClass(),
                allergens);
    }
}
