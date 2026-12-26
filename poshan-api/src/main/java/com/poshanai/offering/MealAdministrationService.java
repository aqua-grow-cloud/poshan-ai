package com.poshanai.offering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.offering.internal.Meal;
import com.poshanai.offering.internal.MealRepository;
import com.poshanai.offering.internal.OfferedRecipe;
import com.poshanai.offering.internal.OfferedRecipeRepository;
import com.poshanai.offering.internal.RecipeVersion;
import com.poshanai.offering.internal.RecipeVersionRepository;
import com.poshanai.offering.internal.ReferenceRepository;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.NutritionistDirectoryService;
import com.poshanai.partner.OrganisationMarketService;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The platform turns published recipes into meals and alone sets their price. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealAdministrationService {

    private final MealRepository mealRepository;
    private final OfferedRecipeRepository offeredRecipeRepository;
    private final ReferenceRepository referenceRepository;
    private final RecipeVersionRepository recipeVersionRepository;
    private final MealOfferService mealOfferService;
    private final NutritionistDirectoryService nutritionistDirectoryService;
    private final KitchenService kitchenService;
    private final OrganisationMarketService organisationMarketService;
    private final MarketService marketService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<MealOffer> all(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return mealOfferService.all();
    }

    /** Published recipes that could become a meal today, and in which markets. */
    @Transactional(readOnly = true)
    public List<SellableRecipeView> recipesWithoutMeal(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Map<UUID, Set<String>> used = mealRepository.findAllByOrderByCreatedAt().stream()
                .collect(Collectors.groupingBy(
                        Meal::getRecipeId, Collectors.mapping(Meal::getMarket, Collectors.toSet())));
        LocalDate today = LocalDate.now(clock);
        return recipeVersionRepository.findWithStatus(ContentStatus.PUBLISHED).stream()
                .filter(RecipeVersion::isForSale)
                .filter(version -> version.missingRightOn(today).isEmpty())
                .map(version -> new SellableRecipeView(
                        version.getRecipeId(),
                        version.getName(),
                        version.getCategory(),
                        version.getServingSizeG(),
                        marketService.all().stream()
                                .map(Market::code)
                                .filter(market -> !used.getOrDefault(version.getRecipeId(), Set.of())
                                        .contains(market))
                                .toList(),
                        nutritionistDirectoryService.of(version.getOrganisationId())))
                .filter(recipe -> !recipe.markets().isEmpty())
                .toList();
    }

    @Transactional
    public MealOffer create(AccountView caller, UUID recipeId, String marketCode, MealInput input) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Market chosen = marketService.require(marketCode);
        chosen.requirePrice(input.priceCents());
        chosen.tax().requireRate(input.taxPercent());
        String market = chosen.code();
        if (referenceRepository.findById(recipeId).isPresent()) {
            throw new BusinessRuleViolationException("This is an educational reference. It can never be sold.");
        }
        OfferedRecipe recipe = offeredRecipeRepository
                .findById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        RecipeVersion version = recipeVersionRepository
                .findPublished(recipe.getId())
                .orElseThrow(() -> new BusinessRuleViolationException("This recipe has no published version."));
        if (!version.isForSale()) {
            throw new BusinessRuleViolationException("This recipe was not published for sale.");
        }
        version.missingRightOn(LocalDate.now(clock)).ifPresent(right -> {
            throw new BusinessRuleViolationException("This recipe cannot be sold. Missing: " + right + ".");
        });
        requireKitchens(market, input.kitchenIds());
        Meal meal = mealRepository.save(new Meal(recipeId, market, input, clock.instant()));
        record(
                AuditAction.MEAL_CREATED,
                caller,
                meal,
                Map.of("market", market, "priceCents", String.valueOf(input.priceCents())));
        return mealOfferService.offer(meal, LocalDate.now(clock));
    }

    /** A new price counts for every week that is not locked yet; locked weeks carry their own copy. */
    @Transactional
    public MealOffer change(AccountView caller, UUID mealId, MealInput input) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Meal meal = find(mealId);
        Market market = marketService.require(meal.getMarket());
        market.requirePrice(input.priceCents());
        market.tax().requireRate(input.taxPercent());
        requireKitchens(meal.getMarket(), input.kitchenIds());
        int before = meal.getPriceCents();
        meal.write(input, clock.instant());
        record(
                AuditAction.MEAL_CHANGED,
                caller,
                meal,
                Map.of("priceCentsBefore", String.valueOf(before), "priceCents", String.valueOf(input.priceCents())));
        return mealOfferService.offer(meal, LocalDate.now(clock));
    }

    @Transactional
    public MealOffer activate(AccountView caller, UUID mealId, boolean active) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Meal meal = find(mealId);
        LocalDate today = LocalDate.now(clock);
        meal.activate(active, clock.instant());
        MealOffer offer = mealOfferService.offer(meal, today);
        if (active) {
            if (!offer.sellable()) {
                throw new BusinessRuleViolationException(
                        "This meal cannot be sold: " + String.join("; ", offer.problems()) + ".");
            }
            if (meal.getKitchenIds().stream().noneMatch(id -> partnerEligibilityService.kitchenMayWork(id, today))) {
                throw new BusinessRuleViolationException("No checked kitchen can cook this meal.");
            }
        }
        record(AuditAction.MEAL_CHANGED, caller, meal, Map.of("active", String.valueOf(active)));
        return offer;
    }

    private void requireKitchens(String market, Set<UUID> kitchenIds) {
        if (kitchenService.namesOf(kitchenIds).size() != kitchenIds.size()) {
            throw new InvalidInputException("At least one of these kitchens does not exist.");
        }
        for (UUID kitchenId : kitchenIds) {
            UUID organisationId = kitchenService.find(kitchenId).orElseThrow().organisationId();
            if (!organisationMarketService.of(organisationId).equals(market)) {
                throw new InvalidInputException("At least one of these kitchens is in another country.");
            }
        }
    }

    private Meal find(UUID mealId) {
        return mealRepository
                .findById(mealId)
                .orElseThrow(() -> new ResourceNotFoundException("This meal does not exist."));
    }

    private void record(AuditAction action, AccountView caller, Meal meal, Map<String, String> metadata) {
        auditService.record(action, caller.id(), null, "meal", meal.getId(), metadata);
    }
}
