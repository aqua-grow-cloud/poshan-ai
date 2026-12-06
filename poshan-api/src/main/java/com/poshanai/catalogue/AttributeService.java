package com.poshanai.catalogue;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.internal.Attribute;
import com.poshanai.catalogue.internal.AttributeClass;
import com.poshanai.catalogue.internal.AttributeClassRepository;
import com.poshanai.catalogue.internal.AttributeOption;
import com.poshanai.catalogue.internal.AttributeOptionRepository;
import com.poshanai.catalogue.internal.AttributeRepository;
import com.poshanai.catalogue.internal.CategoryRepository;
import com.poshanai.catalogue.internal.CategoryTree;
import com.poshanai.catalogue.internal.Recipe;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.catalogue.internal.RecipeViews;
import com.poshanai.identity.AccountView;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classification attributes: classes of attributes attached to categories, and the values recipes carry. Everyone
 * signed in may read the definitions; only the operator changes them. Like categories they are not reviewed.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AttributeService {

    private static final List<String> YES_NO = List.of("Yes", "No");

    private final CatalogueAccessService catalogueAccessService;
    private final AttributeClassRepository attributeClassRepository;
    private final AttributeRepository attributeRepository;
    private final AttributeOptionRepository attributeOptionRepository;
    private final CategoryRepository categoryRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeViews recipeViews;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AttributeClassView> browse() {
        return views();
    }

    /** True when some attribute class is attached to the category, so the category cannot go. */
    @Transactional(readOnly = true)
    public boolean isAttachedToClass(UUID categoryId) {
        return attributeClassRepository.findAllByOrderByNameAsc().stream()
                .anyMatch(attributeClass -> attributeClass.getCategoryIds().contains(categoryId));
    }

    @Transactional
    public List<AttributeClassView> createClass(AccountView caller, String name, Set<UUID> categoryIds) {
        catalogueAccessService.requireOperator(caller);
        String clean = cleanName(name, "An attribute class");
        requireFreeClassName(clean, null);
        requireCategories(categoryIds);
        AttributeClass created =
                attributeClassRepository.save(AttributeClass.create(clean, categoryIds, clock.instant()));
        audit(caller, "class", created.getId(), clean, "created");
        return views();
    }

    @Transactional
    public List<AttributeClassView> updateClass(AccountView caller, UUID classId, String name, Set<UUID> categoryIds) {
        catalogueAccessService.requireOperator(caller);
        AttributeClass attributeClass = findClass(classId);
        String clean = cleanName(name, "An attribute class");
        requireFreeClassName(clean, classId);
        requireCategories(categoryIds);
        attributeClass.change(clean, categoryIds, clock.instant());
        audit(caller, "class", classId, clean, "changed");
        return views();
    }

    /** Only an empty class can go, so no value is lost silently. */
    @Transactional
    public List<AttributeClassView> deleteClass(AccountView caller, UUID classId) {
        catalogueAccessService.requireOperator(caller);
        AttributeClass attributeClass = findClass(classId);
        if (attributeRepository.existsByClassId(classId)) {
            throw new BusinessRuleViolationException("This class still has attributes. Delete them first.");
        }
        attributeClassRepository.delete(attributeClass);
        audit(caller, "class", classId, attributeClass.getName(), "deleted");
        return views();
    }

    /** @param labels the options for a single or multiple choice; ignored for yes/no, which has Yes and No */
    @Transactional
    public List<AttributeClassView> createAttribute(
            AccountView caller, UUID classId, String name, AttributeKind kind, List<String> labels) {
        catalogueAccessService.requireOperator(caller);
        findClass(classId);
        String clean = cleanName(name, "An attribute");
        requireFreeAttributeName(clean, classId, null);
        List<String> options = kind == AttributeKind.YES_NO ? YES_NO : cleanLabels(labels);
        var now = clock.instant();
        Attribute attribute = attributeRepository.save(
                Attribute.create(classId, clean, kind, attributeRepository.countByClassId(classId), now));
        for (int position = 0; position < options.size(); position++) {
            attributeOptionRepository.save(AttributeOption.create(attribute.getId(), options.get(position), position));
        }
        audit(caller, "attribute", attribute.getId(), clean, "created");
        return views();
    }

    /**
     * Renames an attribute and sets its options in order: an input with an id keeps that option (renamed), one
     * without is new, and an existing option left out is removed unless a recipe carries it. Yes/no keeps Yes and No.
     */
    @Transactional
    public List<AttributeClassView> updateAttribute(
            AccountView caller, UUID attributeId, String name, List<AttributeOptionInput> inputs) {
        catalogueAccessService.requireOperator(caller);
        Attribute attribute = findAttribute(attributeId);
        String clean = cleanName(name, "An attribute");
        requireFreeAttributeName(clean, attribute.getClassId(), attributeId);
        attribute.rename(clean, clock.instant());
        if (attribute.getKind() != AttributeKind.YES_NO) {
            replaceOptions(attribute, inputs);
        }
        audit(caller, "attribute", attributeId, clean, "changed");
        return views();
    }

    /** Only an attribute that no recipe carries can go. */
    @Transactional
    public List<AttributeClassView> deleteAttribute(AccountView caller, UUID attributeId) {
        catalogueAccessService.requireOperator(caller);
        Attribute attribute = findAttribute(attributeId);
        List<AttributeOption> options = attributeOptionRepository.findAllByAttributeIdOrderByPositionAsc(attributeId);
        if (options.stream().anyMatch(option -> recipeRepository.existsWithOption(option.getId()))) {
            throw new BusinessRuleViolationException("Recipes still carry values of this attribute. Clear them first.");
        }
        options.forEach(attributeOptionRepository::delete);
        attributeRepository.delete(attribute);
        audit(caller, "attribute", attributeId, attribute.getName(), "deleted");
        return views();
    }

    /**
     * Sets exactly these values on a catalogue recipe, whatever its review state. Each value must belong to a class
     * that applies to the recipe's categories, and a single choice or yes/no attribute takes only one.
     */
    @Transactional
    public RecipeDetailView describe(AccountView caller, UUID recipeId, Set<UUID> optionIds) {
        catalogueAccessService.requireOperator(caller);
        Recipe recipe = recipeRepository
                .findKnowledgeBaseById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        List<AttributeOption> options = attributeOptionRepository.findAllByIdIn(optionIds);
        if (options.size() != optionIds.size()) {
            throw new ResourceNotFoundException("Some of these values do not exist.");
        }
        Map<UUID, Attribute> attributes = attributesOf(options);
        Set<UUID> applicable = applicableAttributeIds(recipe);
        Map<UUID, Integer> perAttribute = new HashMap<>();
        for (AttributeOption option : options) {
            Attribute attribute = attributes.get(option.getAttributeId());
            if (!applicable.contains(attribute.getId())) {
                throw new BusinessRuleViolationException(
                        "These attributes do not apply to a recipe in its categories.");
            }
            if (perAttribute.merge(attribute.getId(), 1, Integer::sum) > 1
                    && !attribute.getKind().allowsSeveral()) {
                throw new BusinessRuleViolationException("This attribute takes only one value.");
            }
        }
        recipe.describeAs(optionIds, clock.instant());
        auditService.record(
                AuditAction.RECIPE_DESCRIBED,
                caller.id(),
                null,
                "recipe",
                recipe.getId(),
                Map.of("key", recipe.getImportKey(), "values", String.valueOf(optionIds.size())));
        log.info("Recipe {} now carries {} attribute values", recipe.getImportKey(), optionIds.size());
        return recipeViews.detail(recipe);
    }

    /** Drops the values of a recipe whose class no longer applies, after its categories changed. */
    @Transactional
    public void dropInapplicableValues(Recipe recipe) {
        if (recipe.getAttributeOptionIds().isEmpty()) {
            return;
        }
        Set<UUID> applicable = applicableAttributeIds(recipe);
        List<AttributeOption> carried = attributeOptionRepository.findAllByIdIn(recipe.getAttributeOptionIds());
        Set<UUID> kept = carried.stream()
                .filter(option -> applicable.contains(option.getAttributeId()))
                .map(AttributeOption::getId)
                .collect(Collectors.toSet());
        if (kept.size() != recipe.getAttributeOptionIds().size()) {
            recipe.describeAs(kept, clock.instant());
        }
    }

    private void replaceOptions(Attribute attribute, List<AttributeOptionInput> inputs) {
        List<AttributeOption> existing =
                attributeOptionRepository.findAllByAttributeIdOrderByPositionAsc(attribute.getId());
        Map<UUID, AttributeOption> byId =
                existing.stream().collect(Collectors.toMap(AttributeOption::getId, option -> option));
        List<String> labels =
                cleanLabels(inputs.stream().map(AttributeOptionInput::label).toList());
        Set<UUID> kept = new HashSet<>();
        for (int position = 0; position < inputs.size(); position++) {
            UUID id = inputs.get(position).id();
            if (id == null) {
                attributeOptionRepository.save(
                        AttributeOption.create(attribute.getId(), labels.get(position), position));
            } else if (byId.containsKey(id)) {
                byId.get(id).place(labels.get(position), position);
                kept.add(id);
            } else {
                throw new ResourceNotFoundException("Some of these values do not exist.");
            }
        }
        for (AttributeOption option : existing) {
            if (kept.contains(option.getId())) {
                continue;
            }
            if (recipeRepository.existsWithOption(option.getId())) {
                throw new BusinessRuleViolationException(
                        "Recipes still carry the value '" + option.getLabel() + "'. Clear it from them first.");
            }
            attributeOptionRepository.delete(option);
        }
    }

    /** The attributes whose class is attached to a category the recipe sits in, or to one above it. */
    private Set<UUID> applicableAttributeIds(Recipe recipe) {
        CategoryTree tree = new CategoryTree(categoryRepository.findAllByOrderByNameAsc());
        Set<UUID> reached = new HashSet<>();
        recipe.getCategoryIds().stream().filter(tree::contains).forEach(id -> reached.addAll(tree.pathTo(id)));
        Set<UUID> classIds = attributeClassRepository.findAllByOrderByNameAsc().stream()
                .filter(attributeClass ->
                        attributeClass.getCategoryIds().stream().anyMatch(reached::contains))
                .map(AttributeClass::getId)
                .collect(Collectors.toSet());
        return attributeRepository.findAllByOrderByPositionAsc().stream()
                .filter(attribute -> classIds.contains(attribute.getClassId()))
                .map(Attribute::getId)
                .collect(Collectors.toSet());
    }

    private Map<UUID, Attribute> attributesOf(List<AttributeOption> options) {
        Set<UUID> ids = options.stream().map(AttributeOption::getAttributeId).collect(Collectors.toSet());
        return attributeRepository.findAllByIdIn(ids).stream().collect(Collectors.toMap(Attribute::getId, a -> a));
    }

    private List<AttributeClassView> views() {
        Map<UUID, List<AttributeOption>> optionsOf = attributeOptionRepository.findAllByOrderByPositionAsc().stream()
                .collect(Collectors.groupingBy(AttributeOption::getAttributeId));
        Map<UUID, List<Attribute>> attributesOf = attributeRepository.findAllByOrderByPositionAsc().stream()
                .collect(Collectors.groupingBy(Attribute::getClassId));
        return attributeClassRepository.findAllByOrderByNameAsc().stream()
                .map(attributeClass -> new AttributeClassView(
                        attributeClass.getId(),
                        attributeClass.getName(),
                        attributeClass.getCategoryIds().stream().sorted().toList(),
                        attributesOf.getOrDefault(attributeClass.getId(), List.of()).stream()
                                .map(attribute -> new AttributeClassView.AttributeView(
                                        attribute.getId(),
                                        attribute.getName(),
                                        attribute.getKind(),
                                        optionsOf.getOrDefault(attribute.getId(), List.of()).stream()
                                                .map(option -> new AttributeClassView.OptionView(
                                                        option.getId(), option.getLabel()))
                                                .toList()))
                                .toList()))
                .toList();
    }

    private void requireCategories(Set<UUID> categoryIds) {
        if (categoryRepository.findAllByIdIn(categoryIds).size() != categoryIds.size()) {
            throw new ResourceNotFoundException("Some of these categories do not exist.");
        }
    }

    private void requireFreeClassName(String name, UUID exceptId) {
        boolean taken = attributeClassRepository.findAllByOrderByNameAsc().stream()
                .anyMatch(other ->
                        !other.getId().equals(exceptId) && other.getName().equalsIgnoreCase(name));
        if (taken) {
            throw new BusinessRuleViolationException("An attribute class with this name already exists.");
        }
    }

    private void requireFreeAttributeName(String name, UUID classId, UUID exceptId) {
        boolean taken = attributeRepository.findAllByOrderByPositionAsc().stream()
                .anyMatch(other -> other.getClassId().equals(classId)
                        && !other.getId().equals(exceptId)
                        && other.getName().equalsIgnoreCase(name));
        if (taken) {
            throw new BusinessRuleViolationException("This class already has an attribute with this name.");
        }
    }

    private static String cleanName(String name, String what) {
        String clean = name == null ? "" : name.strip();
        if (clean.isEmpty() || clean.length() > 80) {
            throw new InvalidInputException(what + " needs a name of 1 to 80 characters.");
        }
        return clean;
    }

    /** At least one option, each 1 to 80 characters, none repeated ignoring case. */
    private static List<String> cleanLabels(List<String> labels) {
        List<String> clean = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String label : labels == null ? List.<String>of() : labels) {
            String stripped = label == null ? "" : label.strip();
            if (stripped.isEmpty() || stripped.length() > 80) {
                throw new InvalidInputException("A value needs 1 to 80 characters.");
            }
            if (!seen.add(stripped.toLowerCase(Locale.ROOT))) {
                throw new InvalidInputException("A value appears twice.");
            }
            clean.add(stripped);
        }
        if (clean.isEmpty()) {
            throw new InvalidInputException("An attribute needs at least one value.");
        }
        return clean;
    }

    private AttributeClass findClass(UUID classId) {
        return attributeClassRepository
                .findById(classId)
                .orElseThrow(() -> new ResourceNotFoundException("This attribute class does not exist."));
    }

    private Attribute findAttribute(UUID attributeId) {
        return attributeRepository
                .findById(attributeId)
                .orElseThrow(() -> new ResourceNotFoundException("This attribute does not exist."));
    }

    private void audit(AccountView caller, String type, UUID id, String name, String change) {
        auditService.record(
                AuditAction.ATTRIBUTE_CHANGED, caller.id(), null, type, id, Map.of("name", name, "change", change));
        log.info("Attribute {} was {}", type, change);
    }
}
