package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.CatalogueFile;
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

/**
 * Applies the categories of an import file. Categories are not reviewed, so an existing one is never in conflict;
 * but a file may not move it, because that could put a subtree somewhere the operator did not choose.
 */
@Component
@RequiredArgsConstructor
public class CategoryImporter {

    private final CategoryRepository categoryRepository;

    /** Keys the recipes of the file sit in which the file itself does not define. */
    public Set<String> existingKeys(CatalogueFile file) {
        Set<String> inFile = new HashSet<>();
        file.categories().forEach(category -> inFile.add(category.key()));
        Set<String> wanted = new HashSet<>();
        file.recipes()
                .forEach(recipe -> recipe.categories().stream()
                        .filter(key -> !inFile.contains(key))
                        .forEach(wanted::add));
        if (wanted.isEmpty()) {
            return Set.of();
        }
        Set<String> found = new HashSet<>();
        categoryRepository.findAllByImportKeyIn(wanted).forEach(category -> found.add(category.getImportKey()));
        return found;
    }

    /** What the file says that would move a category already in the catalogue. */
    public List<String> conflicts(List<CatalogueFile.CategoryEntry> entries) {
        List<String> problems = new ArrayList<>();
        if (entries.isEmpty()) {
            return problems;
        }
        List<Category> existing = categoryRepository.findAllByImportKeyIn(
                entries.stream().map(CatalogueFile.CategoryEntry::key).toList());
        Map<UUID, String> keyById = new HashMap<>();
        existing.forEach(category -> keyById.put(category.getId(), category.getImportKey()));
        Map<String, CatalogueFile.CategoryEntry> entryByKey = new HashMap<>();
        entries.forEach(entry -> entryByKey.put(entry.key(), entry));
        for (Category category : existing) {
            CatalogueFile.CategoryEntry entry = entryByKey.get(category.getImportKey());
            String filesParent = entry.parentKey();
            String currentParent = category.getParentId() == null ? null : keyById.get(category.getParentId());
            boolean sameParent = category.getParentId() == null
                    ? filesParent == null
                    : filesParent != null && filesParent.equals(currentParent);
            if (!sameParent) {
                problems.add("Category '" + category.getImportKey()
                        + "' is already in the catalogue under a different parent. Move it on the Categories screen.");
            }
        }
        return problems;
    }

    /** Creates the categories that are new and renames those whose name changed; returns every key's id. */
    public Map<String, UUID> apply(CatalogueFile file, Instant now) {
        Set<String> wanted = new HashSet<>();
        file.categories().forEach(category -> wanted.add(category.key()));
        file.recipes().forEach(recipe -> wanted.addAll(recipe.categories()));
        Map<String, UUID> idByKey = new HashMap<>();
        if (wanted.isEmpty()) {
            return idByKey;
        }
        Map<String, Category> existingByKey = new HashMap<>();
        categoryRepository.findAllByImportKeyIn(wanted).forEach(category -> {
            existingByKey.put(category.getImportKey(), category);
            idByKey.put(category.getImportKey(), category.getId());
        });

        Map<String, CatalogueFile.CategoryEntry> pending = new HashMap<>();
        for (CatalogueFile.CategoryEntry entry : file.categories()) {
            Category existing = existingByKey.get(entry.key());
            if (existing == null) {
                pending.put(entry.key(), entry);
            } else if (!existing.getName().equals(entry.name().strip())) {
                existing.rename(entry.name().strip(), now);
            }
        }
        // Parents first: a new category waits until its parent has an id. The checker ruled out cycles.
        while (!pending.isEmpty()) {
            boolean progressed = false;
            for (CatalogueFile.CategoryEntry entry : List.copyOf(pending.values())) {
                if (entry.parentKey() == null || idByKey.containsKey(entry.parentKey())) {
                    UUID parentId = entry.parentKey() == null ? null : idByKey.get(entry.parentKey());
                    Category created = categoryRepository.save(
                            Category.create(entry.key(), entry.name().strip(), parentId, now));
                    idByKey.put(entry.key(), created.getId());
                    pending.remove(entry.key());
                    progressed = true;
                }
            }
            if (!progressed) {
                throw new IllegalStateException("A category's parent was neither created nor found.");
            }
        }
        return idByKey;
    }
}
