package com.poshanai.catalogue;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.internal.Category;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The category tree and which recipes sit in it. Everyone signed in may browse it (counting published recipes);
 * only the operator changes it. Categories are not reviewed, so changes take effect at once.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CategoryService {

    private final CatalogueAccessService catalogueAccessService;
    private final CategoryRepository categoryRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeViews recipeViews;
    private final AttributeService attributeService;
    private final AuditService auditService;
    private final Clock clock;

    /** The tree as families see it: counts only published recipes. */
    @Transactional(readOnly = true)
    public List<CategoryView> browse() {
        return views(recipeRepository.findAllPublished());
    }

    /** The tree as the operator sees it: counts recipes in every state. */
    @Transactional(readOnly = true)
    public List<CategoryView> manage(AccountView caller) {
        catalogueAccessService.requireOperator(caller);
        return views(recipeRepository.findAllKnowledgeBase());
    }

    @Transactional
    public List<CategoryView> create(AccountView caller, String name, UUID parentId) {
        catalogueAccessService.requireOperator(caller);
        String clean = cleanName(name);
        if (parentId != null) {
            find(parentId);
        }
        requireFreeName(clean, parentId, null);
        Category category = categoryRepository.save(Category.create(null, clean, parentId, clock.instant()));
        audit(caller, category, "created");
        return views(recipeRepository.findAllKnowledgeBase());
    }

    /** Renames a category and moves it under another one (or to the top when the parent is null). */
    @Transactional
    public List<CategoryView> update(AccountView caller, UUID categoryId, String name, UUID parentId) {
        catalogueAccessService.requireOperator(caller);
        Category category = find(categoryId);
        String clean = cleanName(name);
        if (parentId != null) {
            find(parentId);
            CategoryTree tree = new CategoryTree(categoryRepository.findAllByOrderByNameAsc());
            if (tree.subtreeOf(categoryId).contains(parentId)) {
                throw new BusinessRuleViolationException("A category cannot go under itself or one of its own.");
            }
        }
        requireFreeName(clean, parentId, categoryId);
        var now = clock.instant();
        category.rename(clean, now);
        category.moveUnder(parentId, now);
        audit(caller, category, "changed");
        return views(recipeRepository.findAllKnowledgeBase());
    }

    /** Only an empty category can go: no subcategories and no recipes. Nothing is detached silently. */
    @Transactional
    public List<CategoryView> delete(AccountView caller, UUID categoryId) {
        catalogueAccessService.requireOperator(caller);
        Category category = find(categoryId);
        if (categoryRepository.existsByParentId(categoryId)) {
            throw new BusinessRuleViolationException("This category has subcategories. Move or delete them first.");
        }
        if (attributeService.isAttachedToClass(categoryId)) {
            throw new BusinessRuleViolationException(
                    "An attribute class is attached to this category. Detach it first.");
        }
        if (recipeRepository.existsInCategory(categoryId)) {
            throw new BusinessRuleViolationException("Recipes are still in this category. Move them out first.");
        }
        categoryRepository.delete(category);
        audit(caller, category, "deleted");
        return views(recipeRepository.findAllKnowledgeBase());
    }

    /** Puts a catalogue recipe in exactly these categories (none clears them), whatever its review state. */
    @Transactional
    public RecipeDetailView classify(AccountView caller, UUID recipeId, Set<UUID> categoryIds) {
        catalogueAccessService.requireOperator(caller);
        Recipe recipe = recipeRepository
                .findKnowledgeBaseById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        if (categoryRepository.findAllByIdIn(categoryIds).size() != categoryIds.size()) {
            throw new ResourceNotFoundException("Some of these categories do not exist.");
        }
        recipe.classifyAs(categoryIds, clock.instant());
        attributeService.dropInapplicableValues(recipe);
        auditService.record(
                AuditAction.RECIPE_CLASSIFIED,
                caller.id(),
                null,
                "recipe",
                recipe.getId(),
                Map.of("key", recipe.getImportKey(), "categories", String.valueOf(categoryIds.size())));
        log.info("Recipe {} was put in {} categories", recipe.getImportKey(), categoryIds.size());
        return recipeViews.detail(recipe);
    }

    private List<CategoryView> views(List<Recipe> recipes) {
        List<Category> categories = categoryRepository.findAllByOrderByNameAsc();
        CategoryTree tree = new CategoryTree(categories);
        // A recipe counts once in every category on the way up from each category it sits in.
        Map<UUID, Integer> counts = new java.util.HashMap<>();
        for (Recipe recipe : recipes) {
            Set<UUID> reached = new HashSet<>();
            recipe.getCategoryIds().stream().filter(tree::contains).forEach(id -> reached.addAll(tree.pathTo(id)));
            reached.forEach(id -> counts.merge(id, 1, Integer::sum));
        }
        return categories.stream()
                .map(category -> new CategoryView(
                        category.getId(),
                        category.getName(),
                        category.getParentId(),
                        counts.getOrDefault(category.getId(), 0)))
                .toList();
    }

    private Category find(UUID categoryId) {
        return categoryRepository
                .findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("This category does not exist."));
    }

    private void requireFreeName(String name, UUID parentId, UUID exceptId) {
        boolean taken = categoryRepository.findAllByOrderByNameAsc().stream()
                .anyMatch(other -> !other.getId().equals(exceptId)
                        && java.util.Objects.equals(other.getParentId(), parentId)
                        && other.getName().equalsIgnoreCase(name));
        if (taken) {
            throw new BusinessRuleViolationException("A category with this name already exists here.");
        }
    }

    private static String cleanName(String name) {
        String clean = name == null ? "" : name.strip();
        if (clean.isEmpty() || clean.length() > 80) {
            throw new InvalidInputException("A category name needs 1 to 80 characters.");
        }
        return clean;
    }

    private void audit(AccountView caller, Category category, String change) {
        auditService.record(
                AuditAction.CATEGORY_CHANGED,
                caller.id(),
                null,
                "category",
                category.getId(),
                Map.of("name", category.getName(), "change", change));
        log.info("Category was {}", change);
    }
}
