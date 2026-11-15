package com.poshanai.mealplanning.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientOptionView;
import com.poshanai.catalogue.RecipeBrowseService;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeCriteria;
import com.poshanai.identity.AccountView;
import com.poshanai.profile.FoodProfileService;
import com.poshanai.profile.FoodProfileView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The published recipes that fit a person's food preferences. The one rule behind everything that may be put in
 * their plan: what they pick by hand now, what the AI may choose from later.
 */
@Component
@RequiredArgsConstructor
public class PlanCandidates {

    private final FoodProfileService foodProfileService;
    private final RecipeBrowseService recipeBrowseService;

    public List<RecipeCardView> forPerson(AccountView caller) {
        return recipeBrowseService.candidates(criteriaFor(caller), caller.id());
    }

    /** What the person's food preferences ask of a recipe. */
    public RecipeCriteria criteriaFor(AccountView caller) {
        FoodProfileView profile = foodProfileService.get(caller);
        Set<UUID> excluded = new HashSet<>();
        profile.excludedIngredients().stream().map(IngredientOptionView::id).forEach(excluded::add);
        DietTag required = switch (profile.diet()) {
            case ANY -> null;
            case VEGETARIAN -> DietTag.VEGETARIAN;
            case VEGAN -> DietTag.VEGAN;
        };
        return new RecipeCriteria(required, Set.copyOf(profile.cuisines()), profile.maxCookingMinutes(), excluded);
    }
}
