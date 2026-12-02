package com.poshanai.catalogue;

import com.poshanai.catalogue.internal.AdaptationChecker;
import com.poshanai.catalogue.internal.DietTags;
import com.poshanai.catalogue.internal.Ingredient;
import com.poshanai.catalogue.internal.IngredientComposition;
import com.poshanai.catalogue.internal.IngredientCompositionRepository;
import com.poshanai.catalogue.internal.IngredientRepository;
import com.poshanai.catalogue.internal.PublishedRecipeViews;
import com.poshanai.catalogue.internal.Recipe;
import com.poshanai.catalogue.internal.RecipeData;
import com.poshanai.catalogue.internal.RecipeLine;
import com.poshanai.catalogue.internal.RecipeNutrition;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A person's own adapted recipes: variants of a published catalogue recipe with the ingredients that do not fit
 * them swapped or left out. They belong to one person and are never visible to anyone else. The caller says whose
 * preferences apply (as {@link RecipeCriteria}); this service knows nothing of profiles.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AdaptedRecipeService {

    private static final int MAX_REPLACEMENTS = 150;

    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;
    private final AdaptationChecker adaptationChecker;
    private final PublishedRecipeViews publishedRecipeViews;
    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final RecipeNutrition recipeNutrition;
    private final Clock clock;

    /**
     * Published recipes the person cannot use as they are but could adapt: they fit the person's cuisines and cooking
     * time, and fail only because of an ingredient or the diet. Recipes the person already adapted are left out.
     */
    @Transactional(readOnly = true)
    public List<AdaptableRecipeView> adaptable(RecipeCriteria criteria, UUID ownerUserId) {
        Set<UUID> alreadyAdapted = recipeRepository.findAdaptedOwnedBy(ownerUserId).stream()
                .map(Recipe::getParentRecipeId)
                .collect(Collectors.toSet());
        List<Recipe> candidates = recipeRepository.findAllPublished().stream()
                .filter(recipe -> !alreadyAdapted.contains(recipe.getId()))
                .filter(recipe -> fitsCuisineAndTime(recipe, criteria))
                .toList();
        Map<UUID, Ingredient> ingredients = ingredientsOf(candidates);
        List<AdaptableRecipeView> result = new ArrayList<>();
        for (Recipe recipe : candidates) {
            Set<UUID> conflicting = adaptationChecker.conflictsIn(recipe, ingredients, criteria);
            if (!conflicting.isEmpty()) {
                List<String> names = conflicting.stream()
                        .map(id -> ingredients.get(id).getName())
                        .sorted()
                        .toList();
                result.add(new AdaptableRecipeView(
                        publishedRecipeViews.cards(List.of(recipe)).getFirst(), names));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<RecipeCardView> mine(UUID ownerUserId) {
        return publishedRecipeViews.cards(recipeRepository.findAdaptedOwnedBy(ownerUserId));
    }

    /**
     * Makes the person's adapted version of a published recipe from the given changes, which must be exactly the
     * valid adaptation for their preferences. Everything is checked again here, whoever proposed the changes.
     */
    @Transactional
    public RecipeCardView create(
            UUID ownerUserId,
            UUID familyGroupId,
            UUID parentRecipeId,
            List<IngredientSwap> swaps,
            RecipeCriteria criteria) {
        Recipe parent = requireAdaptable(ownerUserId, parentRecipeId, criteria);
        Map<UUID, Ingredient> ingredients = ingredientsFor(parent, swaps);
        adaptationChecker.require(parent, swaps, ingredients, criteria);

        var now = clock.instant();
        List<RecipeLine> lines = swapped(parent, swaps);
        Set<DietTag> tags = DietTags.deriveFrom(lines.stream()
                .map(line -> ingredients.get(line.getIngredientId()).getDietClass())
                .toList());
        RecipeData data = new RecipeData(
                "adapted",
                parent.getKind(),
                parent.getName() + " (adapted)",
                "Adapted for you from " + parent.getName() + ". Changes: " + describe(swaps, ingredients) + ".",
                parent.getCuisine(),
                parent.getPrepMinutes(),
                parent.getCookMinutes(),
                parent.getDifficulty(),
                parent.getServings(),
                null,
                lines,
                List.copyOf(parent.getSteps()));
        Recipe saved =
                recipeRepository.save(Recipe.adaptedFor(ownerUserId, familyGroupId, parentRecipeId, data, tags, now));
        return publishedRecipeViews.cards(List.of(saved)).getFirst();
    }

    /**
     * What to ask the AI about one recipe: its conflicting ingredients and the published ingredients that may replace
     * them. Fails (as saving would) if the recipe cannot be adapted for this person.
     */
    @Transactional(readOnly = true)
    public AdaptationInputs inputsFor(UUID ownerUserId, UUID parentRecipeId, RecipeCriteria criteria) {
        Recipe parent = requireAdaptable(ownerUserId, parentRecipeId, criteria);
        Map<UUID, Ingredient> ingredients = ingredientsFor(parent, List.of());
        Set<UUID> conflicting = adaptationChecker.conflictsIn(parent, ingredients, criteria);
        if (conflicting.isEmpty()) {
            throw new InvalidInputException("This recipe already fits your food preferences.");
        }
        List<AdaptationInputs.ConflictingLine> lines = conflicting.stream()
                .map(id -> new AdaptationInputs.ConflictingLine(
                        id,
                        ingredients.get(id).getName(),
                        parent.getLines().stream()
                                .filter(line -> line.getIngredientId().equals(id))
                                .map(RecipeLine::getQuantityG)
                                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)))
                .sorted(java.util.Comparator.comparing(AdaptationInputs.ConflictingLine::name))
                .toList();
        // Replacements exclude everything the person avoids, so the AI is never told what that is.
        List<IngredientOptionView> allowed = ingredientRepository.findAllPublished().stream()
                .filter(ingredient -> !adaptationChecker.conflicts(ingredient, criteria))
                .limit(MAX_REPLACEMENTS)
                .map(ingredient -> new IngredientOptionView(ingredient.getId(), ingredient.getName()))
                .toList();
        return new AdaptationInputs(parent.getId(), parent.getName(), lines, allowed);
    }

    /** Why these changes would not be accepted, in a plain sentence, or null if they would be. Saves nothing. */
    @Transactional(readOnly = true)
    public String problemWith(
            UUID ownerUserId, UUID parentRecipeId, List<IngredientSwap> swaps, RecipeCriteria criteria) {
        try {
            Recipe parent = requireAdaptable(ownerUserId, parentRecipeId, criteria);
            adaptationChecker.require(parent, swaps, ingredientsFor(parent, swaps), criteria);
            return null;
        } catch (InvalidInputException e) {
            return e.getMessage();
        }
    }

    /** What the changes would do to the recipe, nutrition before and after included. Fails if they are not valid. */
    @Transactional(readOnly = true)
    public AdaptationPreview preview(
            UUID ownerUserId, UUID parentRecipeId, List<IngredientSwap> swaps, RecipeCriteria criteria) {
        Recipe parent = requireAdaptable(ownerUserId, parentRecipeId, criteria);
        Map<UUID, Ingredient> ingredients = ingredientsFor(parent, swaps);
        adaptationChecker.require(parent, swaps, ingredients, criteria);
        List<RecipeLine> lines = swapped(parent, swaps);
        List<AdaptationPreview.Change> changes = swaps.stream()
                .map(swap -> new AdaptationPreview.Change(
                        swap.ingredientId(),
                        ingredients.get(swap.ingredientId()).getName(),
                        swap.replacementIngredientId(),
                        swap.replacementIngredientId() == null
                                ? null
                                : ingredients
                                        .get(swap.replacementIngredientId())
                                        .getName()))
                .toList();
        Set<UUID> ids = new HashSet<>(ingredients.keySet());
        Map<UUID, IngredientComposition> compositions =
                ingredientCompositionRepository.findAllByIngredientIdIn(ids).stream()
                        .collect(Collectors.toMap(IngredientComposition::getIngredientId, Function.identity()));
        return new AdaptationPreview(
                parent.getId(),
                parent.getName(),
                changes,
                recipeNutrition.of(parent, compositions),
                recipeNutrition.ofLines(lines, parent.getServings(), compositions),
                DietTags.deriveFrom(lines.stream()
                                .map(line ->
                                        ingredients.get(line.getIngredientId()).getDietClass())
                                .toList())
                        .stream()
                        .sorted()
                        .toList());
    }

    /** The catalogue recipe, if this person may adapt it now: visible, fits their cuisines and time, no version yet. */
    private Recipe requireAdaptable(UUID ownerUserId, UUID parentRecipeId, RecipeCriteria criteria) {
        Recipe parent = recipeRepository
                .findKnowledgeBaseById(parentRecipeId)
                .filter(recipe -> recipe.isVisibleTo(ownerUserId))
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        if (!fitsCuisineAndTime(parent, criteria)) {
            throw new InvalidInputException(
                    "This recipe does not fit your cuisines or cooking time, which cannot be adapted.");
        }
        boolean alreadyHasOne = recipeRepository.findAdaptedOwnedBy(ownerUserId).stream()
                .anyMatch(adapted -> parentRecipeId.equals(adapted.getParentRecipeId()));
        if (alreadyHasOne) {
            throw new BusinessRuleViolationException("You already have an adapted version of this recipe.");
        }
        return parent;
    }

    private Map<UUID, Ingredient> ingredientsFor(Recipe parent, List<IngredientSwap> swaps) {
        Set<UUID> wanted = new HashSet<>(ingredientsOf(List.of(parent)).keySet());
        swaps.forEach(swap -> {
            if (swap.replacementIngredientId() != null) {
                wanted.add(swap.replacementIngredientId());
            }
        });
        return ingredientRepository.findAllByIdIn(wanted).stream()
                .collect(Collectors.toMap(Ingredient::getId, Function.identity()));
    }

    /** Deletes one of the person's own adapted recipes; anyone else's is "not found". */
    @Transactional
    public void delete(UUID ownerUserId, UUID recipeId) {
        Recipe recipe = recipeRepository
                .findAdaptedByIdAndOwner(recipeId, ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        recipeRepository.delete(recipe);
    }

    private static boolean fitsCuisineAndTime(Recipe recipe, RecipeCriteria criteria) {
        Set<String> cuisines = criteria.cuisines().stream()
                .map(cuisine -> cuisine.strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return (cuisines.isEmpty() || cuisines.contains(recipe.getCuisine().toLowerCase(Locale.ROOT)))
                && (criteria.maxMinutes() == null || recipe.totalMinutes() <= criteria.maxMinutes());
    }

    private Map<UUID, Ingredient> ingredientsOf(List<Recipe> recipes) {
        Set<UUID> ids = recipes.stream()
                .flatMap(recipe -> recipe.getLines().stream())
                .map(RecipeLine::getIngredientId)
                .collect(Collectors.toSet());
        return ids.isEmpty()
                ? Map.of()
                : ingredientRepository.findAllByIdIn(ids).stream()
                        .collect(Collectors.toMap(Ingredient::getId, Function.identity()));
    }

    /** The parent's lines with each swapped ingredient replaced (same amount and estimate flag) or left out. */
    private static List<RecipeLine> swapped(Recipe parent, List<IngredientSwap> swaps) {
        Map<UUID, IngredientSwap> byIngredient =
                swaps.stream().collect(Collectors.toMap(IngredientSwap::ingredientId, Function.identity()));
        List<RecipeLine> lines = new ArrayList<>();
        for (RecipeLine line : parent.getLines()) {
            IngredientSwap swap = byIngredient.get(line.getIngredientId());
            if (swap == null) {
                lines.add(line);
            } else if (swap.replacementIngredientId() != null) {
                lines.add(new RecipeLine(
                        swap.replacementIngredientId(),
                        line.getQuantityG(),
                        line.isQuantityEstimated(),
                        line.getNote()));
            }
        }
        return lines;
    }

    /** Our own sentence for the changes: never words from the AI. */
    private static String describe(List<IngredientSwap> swaps, Map<UUID, Ingredient> ingredients) {
        return swaps.stream()
                .map(swap -> {
                    String original = ingredients.get(swap.ingredientId()).getName();
                    return swap.replacementIngredientId() == null
                            ? "leave out " + original
                            : "use "
                                    + ingredients
                                            .get(swap.replacementIngredientId())
                                            .getName() + " instead of " + original;
                })
                .collect(Collectors.joining("; "));
    }
}
