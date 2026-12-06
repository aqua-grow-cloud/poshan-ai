package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.AttributeKind;
import com.poshanai.catalogue.CatalogueFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Resolves the attribute values an import file puts on its recipes. The definitions (classes, attributes, values)
 * belong to the operator and are never created by a file, so anything the file names that does not exist, does not
 * apply to the recipe's categories, or breaks a single-choice attribute refuses the whole file.
 */
@Component
@RequiredArgsConstructor
public class AttributeImporter {

    private final AttributeClassRepository attributeClassRepository;
    private final AttributeRepository attributeRepository;
    private final AttributeOptionRepository attributeOptionRepository;
    private final CategoryRepository categoryRepository;

    /** What the file's recipes carry: the option ids per recipe key, and whatever is wrong with them. */
    public record Resolution(Map<String, Set<UUID>> optionIdsByRecipe, List<String> problems) {}

    public Resolution resolve(CatalogueFile file) {
        Map<String, Set<UUID>> result = new HashMap<>();
        List<String> problems = new ArrayList<>();
        if (file.recipes().stream().allMatch(recipe -> recipe.attributes().isEmpty())) {
            return new Resolution(result, problems);
        }
        List<AttributeClass> classes = attributeClassRepository.findAllByOrderByNameAsc();
        Map<UUID, List<Attribute>> attributesOf = attributeRepository.findAllByOrderByPositionAsc().stream()
                .collect(Collectors.groupingBy(Attribute::getClassId));
        Map<UUID, List<AttributeOption>> optionsOf = attributeOptionRepository.findAllByOrderByPositionAsc().stream()
                .collect(Collectors.groupingBy(AttributeOption::getAttributeId));
        CategoryTree tree = new CategoryTree(categoryRepository.findAllByOrderByNameAsc());
        Map<String, Category> existingByKey = new HashMap<>();
        categoryRepository
                .findAllByImportKeyIn(file.categories().stream()
                        .map(CatalogueFile.CategoryEntry::key)
                        .toList())
                .forEach(category -> existingByKey.put(category.getImportKey(), category));
        categoryRepository.findAllByOrderByNameAsc().stream()
                .filter(category -> category.getImportKey() != null)
                .forEach(category -> existingByKey.putIfAbsent(category.getImportKey(), category));
        Map<String, String> parentKeyInFile = new HashMap<>();
        file.categories().forEach(category -> parentKeyInFile.put(category.key(), category.parentKey()));

        for (CatalogueFile.RecipeEntry recipe : file.recipes()) {
            Set<UUID> reached = new HashSet<>();
            recipe.categories().forEach(key -> reached.addAll(pathOf(key, existingByKey, parentKeyInFile, tree)));
            Set<UUID> chosen = new HashSet<>();
            Map<UUID, Integer> perAttribute = new HashMap<>();
            for (CatalogueFile.AttributeValueEntry entry : recipe.attributes()) {
                String where = "Recipe '" + recipe.key() + "', attribute '" + entry.attributeClass() + " / "
                        + entry.attribute() + "'";
                AttributeClass attributeClass = classes.stream()
                        .filter(found -> same(found.getName(), entry.attributeClass()))
                        .findFirst()
                        .orElse(null);
                if (attributeClass == null) {
                    problems.add(where + ": there is no such attribute class.");
                    continue;
                }
                Attribute attribute = attributesOf.getOrDefault(attributeClass.getId(), List.of()).stream()
                        .filter(found -> same(found.getName(), entry.attribute()))
                        .findFirst()
                        .orElse(null);
                if (attribute == null) {
                    problems.add(where + ": the class has no such attribute.");
                    continue;
                }
                if (attributeClass.getCategoryIds().stream().noneMatch(reached::contains)) {
                    problems.add(where + ": the class does not apply to the recipe's categories.");
                    continue;
                }
                Set<UUID> forThis = new HashSet<>();
                for (String label : entry.values()) {
                    optionsOf.getOrDefault(attribute.getId(), List.of()).stream()
                            .filter(option -> same(option.getLabel(), label))
                            .findFirst()
                            .ifPresentOrElse(
                                    option -> forThis.add(option.getId()),
                                    () -> problems.add(where + ": there is no value '" + label + "'."));
                }
                if (perAttribute.merge(attribute.getId(), 1, Integer::sum) > 1
                        || (forThis.size() > 1 && attribute.getKind() != AttributeKind.MULTI)) {
                    problems.add(where + ": this attribute takes only one value.");
                }
                chosen.addAll(forThis);
            }
            result.put(recipe.key(), chosen);
        }
        return new Resolution(result, problems);
    }

    /** The category and every ancestor that already exists. A category new in the file has no class attached yet. */
    private static Set<UUID> pathOf(
            String key, Map<String, Category> existingByKey, Map<String, String> parentKeyInFile, CategoryTree tree) {
        Set<UUID> path = new HashSet<>();
        Set<String> seen = new HashSet<>();
        String current = key;
        while (current != null && seen.add(current)) {
            Category existing = existingByKey.get(current);
            if (existing != null) {
                path.addAll(tree.pathTo(existing.getId()));
                break;
            }
            current = parentKeyInFile.get(current);
        }
        return path;
    }

    private static boolean same(String a, String b) {
        return a.strip().toLowerCase(Locale.ROOT).equals(b.strip().toLowerCase(Locale.ROOT));
    }
}
