package com.poshanai.offering;

import com.poshanai.customer.DietaryProfile;
import com.poshanai.customer.DietaryProfileService;
import com.poshanai.identity.AccountView;
import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.offering.internal.Plan;
import com.poshanai.offering.internal.PlanRepository;
import com.poshanai.offering.internal.PlanSlot;
import com.poshanai.offering.internal.PlanVersion;
import com.poshanai.offering.internal.PlanVersionRepository;
import com.poshanai.partner.NutritionistDirectoryService;
import com.poshanai.partner.OrganisationMarketService;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.CoverageView;
import com.poshanai.servicearea.WeekClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What visitors and customers can look at: only what is published and can be sold today in an open market. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MenuService {

    private final MealOfferService mealOfferService;
    private final PlanRepository planRepository;
    private final PlanVersionRepository planVersionRepository;
    private final ReferenceService referenceService;
    private final NutritionistDirectoryService nutritionistDirectoryService;
    private final DietaryProfileService dietaryProfileService;
    private final CoverageService coverageService;
    private final OrganisationMarketService organisationMarketService;
    private final MarketService marketService;
    private final Clock clock;

    /** @param caller null for a visitor; a customer's own diet and exclusions always apply */
    @Transactional(readOnly = true)
    public MenuMealsView meals(AccountView caller, String marketCode, MenuCriteria criteria) {
        Market market = marketService.require(marketCode);
        Map<String, Predicate<MealOffer>> filters = new LinkedHashMap<>();
        if (caller != null) {
            DietaryProfile profile = dietaryProfileService.mine(caller);
            filters.put("dietaryProfile", meal -> meal.suits(profile.diet(), profile.excludedIds()));
        }
        if (criteria.text() != null && !criteria.text().isBlank()) {
            String text = criteria.text().strip().toLowerCase(Locale.ROOT);
            filters.put(
                    "text",
                    meal -> (meal.name() + " " + meal.description() + " " + meal.ingredients())
                            .toLowerCase(Locale.ROOT)
                            .contains(text));
        }
        if (criteria.category() != null) {
            filters.put("category", meal -> meal.category() == criteria.category());
        }
        if (criteria.diet() != null) {
            filters.put("diet", meal -> meal.diets().contains(criteria.diet()));
        }
        if (criteria.cuisine() != null && !criteria.cuisine().isBlank()) {
            filters.put(
                    "cuisine",
                    meal -> meal.cuisine().equalsIgnoreCase(criteria.cuisine().strip()));
        }
        if (criteria.without() != null && !criteria.without().isEmpty()) {
            filters.put("without", meal -> Collections.disjoint(meal.allergens(), criteria.without()));
        }
        if (criteria.maxKcal() != null) {
            // A meal whose calories are unknown cannot be promised to stay below a limit.
            filters.put(
                    "maxKcal",
                    meal -> meal.nutrition().kcal() != null
                            && meal.nutrition().kcal().compareTo(BigDecimal.valueOf(criteria.maxKcal())) <= 0);
        }
        if (criteria.maxMinutes() != null) {
            filters.put("maxMinutes", meal -> meal.prepMinutes() + meal.cookMinutes() <= criteria.maxMinutes());
        }
        if (criteria.nutritionistId() != null) {
            filters.put(
                    "nutritionistId",
                    meal -> meal.nutritionist().organisationId().equals(criteria.nutritionistId()));
        }
        List<MealOffer> all = mealOfferService.sellableToday().stream()
                .filter(meal -> market.open() && meal.market().equals(marketCode))
                .toList();
        List<MealOffer> found = all.stream()
                .filter(meal -> filters.values().stream().allMatch(filter -> filter.test(meal)))
                .toList();
        String removedMost = found.isEmpty() && !all.isEmpty()
                ? filters.entrySet().stream()
                        .max(Comparator.comparingLong(filter ->
                                all.stream().filter(filter.getValue().negate()).count()))
                        .map(Map.Entry::getKey)
                        .orElse(null)
                : null;
        return new MenuMealsView(found, removedMost);
    }

    @Transactional(readOnly = true)
    public MealOffer meal(UUID mealId) {
        return mealOfferService
                .find(mealId, LocalDate.now(clock))
                .filter(meal -> meal.sellable() && marketService.isOpen(meal.market()))
                .orElseThrow(() -> new ResourceNotFoundException("This meal is not available."));
    }

    /** @param postcode null for every plan; otherwise only plans that can be cooked for this address */
    @Transactional(readOnly = true)
    public List<MenuPlanView> plans(String market, String postcode) {
        marketService.require(market);
        UUID areaId = null;
        if (postcode != null && !postcode.isBlank()) {
            CoverageView coverage = coverageService.check(market, postcode);
            if (!coverage.covered()) {
                return List.of();
            }
            areaId = coverage.areaId();
        }
        UUID area = areaId;
        return planVersionRepository.findWithStatus(ContentStatus.PUBLISHED).stream()
                .map(this::toView)
                .flatMap(Optional::stream)
                .filter(plan -> plan.market().equals(market))
                .filter(plan -> area == null || isCookedIn(plan, area))
                .toList();
    }

    @Transactional(readOnly = true)
    public MenuPlanView plan(UUID planId) {
        return planVersionRepository
                .findPublished(planId)
                .flatMap(this::toView)
                .orElseThrow(() -> new ResourceNotFoundException("This plan is not available."));
    }

    @Transactional(readOnly = true)
    public List<ReferenceView> references() {
        return referenceService.published();
    }

    private boolean isCookedIn(MenuPlanView plan, UUID areaId) {
        Set<UUID> planned = plan.slots().stream()
                .filter(slot -> slot.option() == 0)
                .map(PlanSlotInput::mealId)
                .collect(Collectors.toSet());
        return plan.meals().stream()
                .filter(meal -> planned.contains(meal.mealId()))
                .allMatch(meal -> mealOfferService.canBeCookedIn(meal, areaId, LocalDate.now(clock)));
    }

    /** Empty when the plan has ended or one of its meals cannot be sold any more. */
    private Optional<MenuPlanView> toView(PlanVersion version) {
        Plan plan = planRepository.findById(version.getPlanId()).orElseThrow();
        LocalDate today = LocalDate.now(clock);
        Map<UUID, MealOffer> meals = mealOfferService.findAll(
                version.getSlots().stream().map(PlanSlot::getMealId).toList(), today);
        boolean complete = version.getSlots().stream()
                .filter(slot -> slot.getOption() == 0)
                .allMatch(slot -> meals.get(slot.getMealId()).sellable());
        String market = organisationMarketService.of(version.getOrganisationId());
        if (!marketService.isOpen(market)
                || !plan.runsIn(WeekClock.mondayOf(today).plusWeeks(1))
                || !complete) {
            return Optional.empty();
        }
        return Optional.of(new MenuPlanView(
                plan.getId(),
                version.getId(),
                market,
                version.getName(),
                version.getGoal(),
                version.getDescription(),
                version.getDiet(),
                new TreeSet<>(version.getCategories()),
                version.getFirstWeek(),
                plan.getRetiredFrom(),
                nutritionistDirectoryService.of(version.getOrganisationId()),
                version.getSlots().stream()
                        .filter(slot -> slot.getOption() == 0 && slot.getWeek() == 1)
                        .mapToInt(slot -> meals.get(slot.getMealId()).priceCents())
                        .sum(),
                version.getSlots().stream()
                        .filter(slot -> meals.get(slot.getMealId()).sellable())
                        .sorted(Comparator.comparing(PlanSlot::place))
                        .map(slot -> new PlanSlotInput(
                                slot.getWeek(),
                                slot.getWeekday(),
                                slot.getCategory(),
                                slot.getOption(),
                                slot.getMealId()))
                        .toList(),
                meals.values().stream()
                        .filter(MealOffer::sellable)
                        .sorted(Comparator.comparing(MealOffer::name))
                        .toList(),
                PlanService.dailyNutrition(version, meals)));
    }
}
