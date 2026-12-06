package com.poshanai.catalogue;

import com.poshanai.catalogue.internal.AttributeOption;
import com.poshanai.catalogue.internal.AttributeOptionRepository;
import com.poshanai.catalogue.internal.CategoryRepository;
import com.poshanai.catalogue.internal.CategoryTree;
import com.poshanai.catalogue.internal.LikePatterns;
import com.poshanai.catalogue.internal.PublishedRecipeViews;
import com.poshanai.catalogue.internal.Recipe;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.platform.ResourceNotFoundException;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Published recipes for everyone who is signed in, and a person's own adapted recipes for that person only. The catalogue holds no personal data, so there is no
 * family or role to check; drafts and reviewed recipes simply do not exist from this side.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RecipeBrowseService {

    private static final int NO_TIME_LIMIT = Integer.MAX_VALUE;

    private final RecipeRepository recipeRepository;
    private final PublishedRecipeViews publishedRecipeViews;
    private final CategoryRepository categoryRepository;
    private final AttributeOptionRepository attributeOptionRepository;

    @Transactional(readOnly = true)
    public List<RecipeCardView> search(RecipeFilter filter) {
        List<Recipe> matching = recipeRepository.searchPublished(
                LikePatterns.containing(filter.text()),
                filter.cuisine() == null ? "" : filter.cuisine().strip().toLowerCase(Locale.ROOT),
                filter.maxMinutes() == null ? NO_TIME_LIMIT : filter.maxMinutes());
        List<Recipe> withDiet = filter.diet() == null
                ? matching
                : matching.stream()
                        .filter(recipe -> recipe.getDietTags().contains(filter.diet()))
                        .toList();
        List<Recipe> inCategory = filter.categoryId() == null ? withDiet : inCategory(withDiet, filter.categoryId());
        return publishedRecipeViews.cards(withAttributes(inCategory, filter.attributeOptionIds()));
    }

    private List<Recipe> inCategory(List<Recipe> recipes, UUID categoryId) {
        Set<UUID> wanted = new CategoryTree(categoryRepository.findAllByOrderByNameAsc()).subtreeOf(categoryId);
        return recipes.stream()
                .filter(recipe -> recipe.getCategoryIds().stream().anyMatch(wanted::contains))
                .toList();
    }

    /** Within one attribute any chosen value will do; across attributes every one must be met. An unknown value matches nothing. */
    private List<Recipe> withAttributes(List<Recipe> recipes, Set<UUID> optionIds) {
        if (optionIds.isEmpty()) {
            return recipes;
        }
        List<AttributeOption> options = attributeOptionRepository.findAllByIdIn(optionIds);
        if (options.size() != optionIds.size()) {
            return List.of();
        }
        Collection<Set<UUID>> groups = options.stream()
                .collect(Collectors.groupingBy(
                        AttributeOption::getAttributeId,
                        Collectors.mapping(AttributeOption::getId, Collectors.toSet())))
                .values();
        return recipes.stream()
                .filter(recipe -> groups.stream()
                        .allMatch(
                                group -> recipe.getAttributeOptionIds().stream().anyMatch(group::contains)))
                .toList();
    }

    /**
     * Recipes that satisfy the criteria, by name: the published catalogue plus the viewer's own adapted recipes.
     * The same rule serves manual picks and AI planning.
     */
    @Transactional(readOnly = true)
    public List<RecipeCardView> candidates(RecipeCriteria criteria, UUID viewerUserId) {
        Set<String> cuisines = criteria.cuisines().stream()
                .map(cuisine -> cuisine.strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        List<Recipe> fitting = Stream.concat(
                        recipeRepository.findAllPublished().stream(),
                        recipeRepository.findAdaptedOwnedBy(viewerUserId).stream())
                .filter(recipe ->
                        criteria.diet() == null || recipe.getDietTags().contains(criteria.diet()))
                .filter(recipe -> cuisines.isEmpty()
                        || cuisines.contains(recipe.getCuisine().toLowerCase(Locale.ROOT)))
                .filter(recipe -> criteria.maxMinutes() == null || recipe.totalMinutes() <= criteria.maxMinutes())
                .filter(recipe -> recipe.getLines().stream()
                        .noneMatch(line -> criteria.excludedIngredientIds().contains(line.getIngredientId())))
                .toList();
        return publishedRecipeViews.cards(fitting);
    }

    /**
     * Cards for the given ids that this person may see right now (published, and an adapted one only if it is
     * theirs); others are simply absent from the result.
     */
    @Transactional(readOnly = true)
    public Map<UUID, RecipeCardView> cardsOf(Collection<UUID> recipeIds, UUID viewerUserId) {
        if (recipeIds.isEmpty()) {
            return Map.of();
        }
        List<Recipe> published = recipeRepository.findAllByIdIn(recipeIds).stream()
                .filter(recipe -> recipe.isVisibleTo(viewerUserId))
                .toList();
        return publishedRecipeViews.cards(published).stream()
                .collect(Collectors.toMap(RecipeCardView::id, Function.identity()));
    }

    /** The cuisines that published recipes have, each once. */
    @Transactional(readOnly = true)
    public List<String> cuisines() {
        return recipeRepository.publishedCuisines();
    }

    @Transactional(readOnly = true)
    public PublishedRecipeView get(UUID recipeId, UUID viewerUserId) {
        Recipe recipe = recipeRepository
                .findById(recipeId)
                .filter(found -> found.isVisibleTo(viewerUserId))
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        return publishedRecipeViews.detail(recipe);
    }
}
