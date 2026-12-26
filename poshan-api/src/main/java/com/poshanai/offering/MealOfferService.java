package com.poshanai.offering;

import com.poshanai.catalogue.DietTag;
import com.poshanai.offering.internal.Meal;
import com.poshanai.offering.internal.MealRepository;
import com.poshanai.offering.internal.OfferedRecipe;
import com.poshanai.offering.internal.OfferedRecipeRepository;
import com.poshanai.offering.internal.RecipeAnalyser;
import com.poshanai.offering.internal.RecipeAnalysis;
import com.poshanai.offering.internal.RecipeVersion;
import com.poshanai.offering.internal.RecipeVersionRepository;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.NutritionistDirectoryService;
import com.poshanai.partner.NutritionistView;
import com.poshanai.partner.PartnerEligibilityService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Meals with everything that follows from their recipes. Checks no permission: these facts are public. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealOfferService {

    private final MealRepository mealRepository;
    private final RecipeVersionRepository recipeVersionRepository;
    private final OfferedRecipeRepository offeredRecipeRepository;
    private final RecipeAnalyser recipeAnalyser;
    private final NutritionistDirectoryService nutritionistDirectoryService;
    private final KitchenService kitchenService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Optional<MealOffer> find(UUID mealId, LocalDate day) {
        return mealRepository.findById(mealId).map(meal -> offer(meal, day));
    }

    @Transactional(readOnly = true)
    public Map<UUID, MealOffer> findAll(Collection<UUID> mealIds, LocalDate day) {
        return mealRepository.findByIdIn(Set.copyOf(mealIds)).stream()
                .collect(Collectors.toMap(Meal::getId, meal -> offer(meal, day)));
    }

    /** Whether a checked kitchen of this area may cook the meal on this day. */
    @Transactional(readOnly = true)
    public boolean canBeCookedIn(MealOffer meal, UUID areaId, LocalDate day) {
        return kitchenService.inArea(areaId).stream()
                .anyMatch(kitchen -> meal.kitchenIds().contains(kitchen.id())
                        && partnerEligibilityService.kitchenMayWork(kitchen.id(), day));
    }

    /** The ingredients that keep a meal from fitting a diet, by name. */
    @Transactional(readOnly = true)
    Collection<String> against(MealOffer meal, DietTag diet) {
        return recipeVersionRepository
                .findPublished(meal.recipeId())
                .map(version -> recipeAnalyser
                        .analyse(version, meal.portionG(), meal.market())
                        .against(diet))
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    List<MealOffer> all() {
        return mealRepository.findAllByOrderByCreatedAt().stream()
                .map(meal -> offer(meal, LocalDate.now(clock)))
                .toList();
    }

    @Transactional(readOnly = true)
    List<MealOffer> sellableToday() {
        return mealRepository.findByActiveTrueOrderByCreatedAt().stream()
                .map(meal -> offer(meal, LocalDate.now(clock)))
                .filter(MealOffer::sellable)
                .toList();
    }

    /** The meal as it was sold: with the recipe version it had then, whatever has been published since. */
    @Transactional(readOnly = true)
    public MealOffer asSold(UUID mealId, UUID recipeVersionId) {
        return offer(
                mealRepository.findById(mealId).orElseThrow(),
                recipeVersionRepository.findById(recipeVersionId),
                LocalDate.now(clock));
    }

    MealOffer offer(Meal meal, LocalDate day) {
        return offer(meal, recipeVersionRepository.findPublished(meal.getRecipeId()), day);
    }

    private MealOffer offer(Meal meal, Optional<RecipeVersion> published, LocalDate day) {
        OfferedRecipe recipe =
                offeredRecipeRepository.findById(meal.getRecipeId()).orElseThrow();
        NutritionistView nutritionist = nutritionistDirectoryService.of(recipe.getOrganisationId());
        List<String> problems = new ArrayList<>();
        if (!meal.isActive()) {
            problems.add("It is not active");
        }
        if (recipe.getSafetyBlockedAt() != null) {
            problems.add("The recipe is blocked for safety");
        }
        if (published.isEmpty()) {
            problems.add("The recipe has no published version");
            return new MealOffer(
                    meal.getId(),
                    meal.getRecipeId(),
                    null,
                    meal.getMarket(),
                    "",
                    "",
                    meal.getCategory(),
                    "",
                    meal.getPortionG(),
                    meal.getPackaging(),
                    meal.getUseByDays(),
                    meal.getPriceCents(),
                    meal.getTaxPercent(),
                    meal.isActive(),
                    Set.copyOf(meal.getKitchenIds()),
                    0,
                    0,
                    null,
                    List.of(),
                    Set.of(),
                    Set.of(),
                    Set.of(),
                    Set.of(),
                    List.of(),
                    null,
                    nutritionist,
                    problems);
        }
        RecipeVersion version = published.get();
        RecipeAnalysis analysis = recipeAnalyser.analyse(version, meal.getPortionG(), meal.getMarket());
        if (!version.isForSale()) {
            problems.add("The recipe is not meant for sale");
        }
        version.missingRightOn(day).ifPresent(right -> problems.add("This is missing: " + right));
        if (version.getShelfLifeDays() == null || version.getShelfLifeDays() < meal.getUseByDays()) {
            problems.add("The recipe does not keep as long as the meal promises");
        }
        analysis.unpublished()
                .forEach(name -> problems.add("The allergens of this ingredient are not reviewed: " + name));
        return new MealOffer(
                meal.getId(),
                meal.getRecipeId(),
                version.getId(),
                meal.getMarket(),
                version.getName(),
                version.getDescription(),
                meal.getCategory(),
                version.getCuisine(),
                meal.getPortionG(),
                meal.getPackaging(),
                meal.getUseByDays(),
                meal.getPriceCents(),
                meal.getTaxPercent(),
                meal.isActive(),
                Set.copyOf(meal.getKitchenIds()),
                version.getPrepMinutes(),
                version.getCookMinutes(),
                analysis.perServing().perServing(),
                analysis.perServing().missing(),
                analysis.dataSources(),
                analysis.allergens(),
                analysis.diets(),
                analysis.ingredientIds(),
                analysis.ingredientNames(),
                version.getSourceAuthor(),
                nutritionist,
                problems);
    }
}
