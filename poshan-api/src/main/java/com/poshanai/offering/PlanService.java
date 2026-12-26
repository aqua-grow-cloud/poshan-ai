package com.poshanai.offering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.nutrition.Nutrients;
import com.poshanai.offering.internal.ClaimCheck;
import com.poshanai.offering.internal.NutrientTotals;
import com.poshanai.offering.internal.OfferedRecipeRepository;
import com.poshanai.offering.internal.Plan;
import com.poshanai.offering.internal.PlanRepository;
import com.poshanai.offering.internal.PlanSlot;
import com.poshanai.offering.internal.PlanVersion;
import com.poshanai.offering.internal.PlanVersionRepository;
import com.poshanai.partner.OrganisationMarketService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Weekly plans of a nutritionist. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PlanService {

    private static final int NOTICE_DAYS = 14;

    private final PlanRepository planRepository;
    private final PlanVersionRepository planVersionRepository;
    private final OfferedRecipeRepository offeredRecipeRepository;
    private final MealOfferService mealOfferService;
    private final OrganisationMarketService organisationMarketService;
    private final AuthorAccessService authorAccessService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<PlanVersionView> mine(AccountView caller, UUID organisationId) {
        authorAccessService.requireAuthor(caller, organisationId);
        return planVersionRepository.findByOrganisationIdOrderByNameAscVersionNoDesc(organisationId).stream()
                .map(this::toView)
                .toList();
    }

    /** Meals this nutritionist can put into a plan: from their own recipes, and from recipes others share. */
    @Transactional(readOnly = true)
    public List<MealOffer> usableMeals(AccountView caller, UUID organisationId) {
        authorAccessService.requireAuthor(caller, organisationId);
        return mealOfferService.sellableToday().stream()
                .filter(meal -> mayUse(meal, organisationId))
                .toList();
    }

    @Transactional(readOnly = true)
    public PlanVersionView version(AccountView caller, UUID versionId) {
        PlanVersion version = find(versionId);
        authorAccessService.requireAuthorOrReviewer(
                caller, version.getOrganisationId(), version.getReview().getStatus());
        return toView(version);
    }

    /** Without a check of rights, for {@link ReviewSheetService}. A draft counts as not existing. */
    @Transactional(readOnly = true)
    PlanVersionView forReview(UUID versionId) {
        PlanVersion version = find(versionId);
        if (version.getReview().getStatus() == ContentStatus.DRAFT) {
            throw new ResourceNotFoundException("This plan does not exist.");
        }
        return toView(version);
    }

    @Transactional
    public PlanVersionView create(AccountView caller, UUID organisationId, PlanInput input) {
        authorAccessService.requireAuthor(caller, organisationId);
        requireFittingMeals(organisationId, input);
        Plan plan = planRepository.save(new Plan(organisationId, clock.instant()));
        PlanVersion version =
                planVersionRepository.save(new PlanVersion(plan.getId(), organisationId, 1, input, clock.instant()));
        record(AuditAction.CONTENT_CREATED, caller, version);
        return toView(version);
    }

    @Transactional
    public PlanVersionView edit(AccountView caller, UUID versionId, long editVersion, PlanInput input) {
        PlanVersion version = own(caller, versionId);
        AuthorAccessService.requireUnchanged(editVersion, version.getVersion());
        requireFittingMeals(version.getOrganisationId(), input);
        version.edit(input, clock.instant());
        return toView(planVersionRepository.saveAndFlush(version));
    }

    @Transactional
    public PlanVersionView newVersion(AccountView caller, UUID versionId) {
        PlanVersion from = own(caller, versionId);
        planRepository.findByIdForUpdate(from.getPlanId()).orElseThrow();
        List<PlanVersion> all = planVersionRepository.findByPlanIdOrderByVersionNoDesc(from.getPlanId());
        if (all.stream()
                .anyMatch(version -> !version.getReview().getStatus().isReleased()
                        && version.getReview().getStatus() != ContentStatus.WITHDRAWN)) {
            throw new BusinessRuleViolationException("There is already a newer version that is not published yet.");
        }
        PlanVersion draft = planVersionRepository.save(new PlanVersion(
                from.getPlanId(),
                from.getOrganisationId(),
                all.getFirst().getVersionNo() + 1,
                contentOf(from),
                clock.instant()));
        record(AuditAction.CONTENT_CREATED, caller, draft);
        return toView(draft);
    }

    /** Ends the plan with at least two weeks' notice. Subscribers are told and never moved to another plan. */
    @Transactional
    public void retire(AccountView caller, UUID planId, LocalDate from) {
        Plan plan = planRepository
                .findByIdForUpdate(planId)
                .orElseThrow(() -> new ResourceNotFoundException("This plan does not exist."));
        authorAccessService.requireAuthor(caller, plan.getOrganisationId());
        if (from.getDayOfWeek() != DayOfWeek.MONDAY
                || from.isBefore(LocalDate.now(clock).plusDays(NOTICE_DAYS))) {
            throw new InvalidInputException("A plan ends on a Monday at least two weeks from now.");
        }
        PlanVersion published = planVersionRepository
                .findPublished(planId)
                .orElseThrow(() -> new BusinessRuleViolationException("This plan is not published."));
        plan.retire(from);
        auditService.recordForOrganisation(
                AuditAction.PLAN_RETIRED,
                caller.id(),
                plan.getOrganisationId(),
                "plan",
                planId,
                Map.of("from", from.toString()));
        applicationEventPublisher.publishEvent(new PlanRetired(Ids.newId(), planId, published.getName(), from));
    }

    /** What stands between this plan and its publication. */
    List<String> problems(PlanVersion version) {
        List<String> problems = new ArrayList<>();
        version.emptyCells().forEach(cell -> problems.add("This cell is empty: " + cell));
        Map<UUID, MealOffer> meals = mealsOf(version);
        for (MealOffer meal : meals.values()) {
            meal.problems().forEach(problem -> problems.add("'" + meal.name() + "' cannot be sold: " + problem));
            if (meal.sellable() && version.getDiet() != null && !meal.diets().contains(version.getDiet())) {
                problems.add("'" + meal.name() + "' is no longer " + version.getDiet());
            }
        }
        return problems;
    }

    private void requireFittingMeals(UUID organisationId, PlanInput input) {
        Map<UUID, MealOffer> meals = mealOfferService.findAll(
                input.slots().stream().map(PlanSlotInput::mealId).toList(), LocalDate.now(clock));
        for (PlanSlotInput slot : input.slots()) {
            MealOffer meal = meals.get(slot.mealId());
            if (meal == null || !mayUse(meal, organisationId)) {
                throw new InvalidInputException("At least one of these meals cannot be used in your plan.");
            }
            if (meal.category() != slot.category()) {
                throw new BusinessRuleViolationException(
                        "'" + meal.name() + "' is a meal for " + meal.category() + ", not " + slot.category() + ".");
            }
            if (input.diet() != null && !meal.diets().contains(input.diet())) {
                throw new BusinessRuleViolationException("'" + meal.name() + "' does not fit a " + input.diet()
                        + " plan because of: " + String.join(", ", mealOfferService.against(meal, input.diet()))
                        + ".");
            }
        }
    }

    private boolean mayUse(MealOffer meal, UUID organisationId) {
        // A plan is ordered in one country, so a shared recipe counts only as the meal that is sold there.
        return meal.market().equals(organisationMarketService.of(organisationId))
                && offeredRecipeRepository
                        .findById(meal.recipeId())
                        .filter(recipe ->
                                recipe.isShared() || recipe.getOrganisationId().equals(organisationId))
                        .isPresent();
    }

    private Map<UUID, MealOffer> mealsOf(PlanVersion version) {
        return mealOfferService.findAll(
                version.getSlots().stream().map(PlanSlot::getMealId).toList(), LocalDate.now(clock));
    }

    private PlanVersion own(AccountView caller, UUID versionId) {
        PlanVersion version = find(versionId);
        authorAccessService.requireAuthor(caller, version.getOrganisationId());
        return version;
    }

    private PlanVersion find(UUID versionId) {
        return planVersionRepository
                .findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("This plan does not exist."));
    }

    private void record(AuditAction action, AccountView caller, PlanVersion version) {
        auditService.recordForOrganisation(
                action,
                caller.id(),
                version.getOrganisationId(),
                "plan_version",
                version.getId(),
                Map.of("versionNo", String.valueOf(version.getVersionNo())));
    }

    private PlanVersionView toView(PlanVersion version) {
        Map<UUID, MealOffer> meals = mealsOf(version);
        return new PlanVersionView(
                version.getId(),
                version.getPlanId(),
                version.getOrganisationId(),
                version.getVersionNo(),
                version.getVersion() == null ? 0 : version.getVersion(),
                version.getReview().getStatus(),
                version.getReview().getReason(),
                version.getFirstWeek(),
                planRepository
                        .findById(version.getPlanId())
                        .map(Plan::getRetiredFrom)
                        .orElse(null),
                contentOf(version),
                dailyNutrition(version, meals),
                problems(version),
                ClaimCheck.claimsIn(version.allText()));
    }

    static List<DayNutrition> dailyNutrition(PlanVersion version, Map<UUID, MealOffer> meals) {
        List<DayNutrition> days = new ArrayList<>();
        for (int week = 1; week <= version.getWeeks(); week++) {
            for (DayOfWeek day : DayOfWeek.values()) {
                int current = week;
                List<Nutrients> parts = new ArrayList<>();
                version.getSlots().stream()
                        .filter(slot -> slot.getWeek() == current && slot.getWeekday() == day && slot.getOption() == 0)
                        .forEach(slot -> parts.add(meals.get(slot.getMealId()).nutrition()));
                Nutrients total = NutrientTotals.sum(parts);
                days.add(new DayNutrition(week, day, total, NutrientTotals.missing(total)));
            }
        }
        return days;
    }

    private static PlanInput contentOf(PlanVersion version) {
        return new PlanInput(
                version.getName(),
                version.getGoal(),
                version.getDescription(),
                version.getDiet(),
                version.getWeeks(),
                new TreeSet<>(version.getCategories()),
                version.getSlots().stream()
                        .sorted(Comparator.comparingInt(PlanSlot::getWeek)
                                .thenComparing(PlanSlot::getWeekday)
                                .thenComparing(PlanSlot::getCategory)
                                .thenComparingInt(PlanSlot::getOption))
                        .map(slot -> new PlanSlotInput(
                                slot.getWeek(),
                                slot.getWeekday(),
                                slot.getCategory(),
                                slot.getOption(),
                                slot.getMealId()))
                        .toList());
    }
}
