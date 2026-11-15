package com.poshanai.mealplanning;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.AdaptableRecipeView;
import com.poshanai.catalogue.AdaptedRecipeService;
import com.poshanai.catalogue.IngredientSwap;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeCriteria;
import com.poshanai.family.FamilyAccessService;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.internal.MealPlanEntryRepository;
import com.poshanai.mealplanning.internal.PlanCandidates;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A person's own adapted recipes, tied to their food preferences and their plans: which recipes they could adapt,
 * saving an adaptation, and deleting one (which also takes it out of their plans). Everything works on the caller
 * only; the preferences that decide what conflicts are theirs.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RecipeAdaptationService {

    private final FamilyAccessService familyAccessService;
    private final AdaptedRecipeService adaptedRecipeService;
    private final PlanCandidates planCandidates;
    private final MealPlanEntryRepository mealPlanEntryRepository;
    private final AuditService auditService;

    /** Published recipes that conflict with this person's ingredients or diet, with what conflicts. */
    @Transactional(readOnly = true)
    public List<AdaptableRecipeView> adaptable(AccountView caller) {
        familyAccessService.requireMember(caller);
        return adaptedRecipeService.adaptable(planCandidates.criteriaFor(caller), caller.id());
    }

    @Transactional(readOnly = true)
    public List<RecipeCardView> mine(AccountView caller) {
        familyAccessService.requireMember(caller);
        return adaptedRecipeService.mine(caller.id());
    }

    /** Saves the person's adapted version. The changes are checked against their own preferences, whoever proposed them. */
    @Transactional
    public RecipeCardView save(AccountView caller, UUID recipeId, List<IngredientSwap> swaps) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        RecipeCriteria criteria = planCandidates.criteriaFor(caller);
        RecipeCardView adapted = adaptedRecipeService.create(caller.id(), familyGroupId, recipeId, swaps, criteria);
        // The audit row says that a recipe was adapted, never which ingredients were swapped.
        auditService.record(AuditAction.RECIPE_ADAPTED, caller.id(), familyGroupId, "recipe", adapted.id(), Map.of());
        log.info("An adapted recipe was saved");
        return adapted;
    }

    @Transactional
    public void delete(AccountView caller, UUID recipeId) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        // Planned meals first: they point at the recipe.
        mealPlanEntryRepository.removeRecipeFromPlansOf(caller.id(), recipeId);
        adaptedRecipeService.delete(caller.id(), recipeId);
        auditService.record(
                AuditAction.ADAPTED_RECIPE_DELETED, caller.id(), familyGroupId, "recipe", recipeId, Map.of());
    }
}
