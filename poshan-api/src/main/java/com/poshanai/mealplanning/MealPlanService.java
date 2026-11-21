package com.poshanai.mealplanning;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.RecipeBrowseService;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.family.FamilyAccessService;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.internal.MealPlan;
import com.poshanai.mealplanning.internal.MealPlanEntry;
import com.poshanai.mealplanning.internal.MealPlanEntryRepository;
import com.poshanai.mealplanning.internal.MealPlanRepository;
import com.poshanai.mealplanning.internal.MealPlanViews;
import com.poshanai.mealplanning.internal.PlanCalendar;
import com.poshanai.mealplanning.internal.PlanCandidates;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A person's own weekly plan. The caller is the owner of every plan it touches and the family is the one of their
 * membership, never something the request names. Recipes can only be picked from what fits their preferences.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealPlanService {

    private final FamilyAccessService familyAccessService;
    private final MealPlanRepository mealPlanRepository;
    private final MealPlanEntryRepository mealPlanEntryRepository;
    private final PlanCandidates planCandidates;
    private final PlanCalendar planCalendar;
    private final MealPlanViews mealPlanViews;
    private final RecipeBrowseService recipeBrowseService;
    private final AuditService auditService;
    private final Clock clock;

    /** The week that contains the given day, or the current week. A week with no plan yet shows empty days. */
    @Transactional(readOnly = true)
    public MealPlanView week(AccountView caller, LocalDate anyDayOfWeek) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        LocalDate weekStart = PlanCalendar.mondayOf(anyDayOfWeek == null ? planCalendar.today() : anyDayOfWeek);
        return view(caller, familyGroupId, weekStart);
    }

    /** The recipes this person may put in their plan, for one slot when given, else for any slot. */
    @Transactional(readOnly = true)
    public List<RecipeCardView> candidates(AccountView caller, MealSlot slot) {
        familyAccessService.requireMember(caller);
        return planCandidates.forPerson(caller).stream()
                .filter(card -> slot == null || slot.accepts(card.kind()))
                .toList();
    }

    @Transactional
    public MealPlanView setEntry(AccountView caller, LocalDate date, MealSlot slot, UUID recipeId) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        LocalDate weekStart = PlanCalendar.mondayOf(date);
        planCalendar.requireEditable(weekStart);
        requirePickable(caller, recipeId, slot);

        var now = clock.instant();
        mealPlanRepository.insertIfAbsent(Ids.newId(), caller.id(), familyGroupId, weekStart, now);
        MealPlan plan = find(caller, familyGroupId, weekStart)
                .orElseThrow(() -> new IllegalStateException("The plan was just created and must exist."));
        mealPlanEntryRepository.upsert(Ids.newId(), plan.getId(), date, slot.name(), recipeId, now);
        auditChange(caller, familyGroupId, plan, "set", date, slot);
        return view(caller, familyGroupId, weekStart);
    }

    @Transactional
    public MealPlanView removeEntry(AccountView caller, LocalDate date, MealSlot slot) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        LocalDate weekStart = PlanCalendar.mondayOf(date);
        planCalendar.requireEditable(weekStart);
        Optional<MealPlan> plan = find(caller, familyGroupId, weekStart);
        if (plan.isPresent() && mealPlanEntryRepository.remove(plan.get().getId(), date, slot) > 0) {
            auditChange(caller, familyGroupId, plan.get(), "removed", date, slot);
        }
        return view(caller, familyGroupId, weekStart);
    }

    private void requirePickable(AccountView caller, UUID recipeId, MealSlot slot) {
        RecipeCardView picked =
                recipeBrowseService.cardsOf(List.of(recipeId), caller.id()).get(recipeId);
        if (picked == null) {
            throw new ResourceNotFoundException("This recipe does not exist.");
        }
        if (!slot.accepts(picked.kind())) {
            throw new InvalidInputException(
                    "This recipe cannot be planned for " + slot.name().toLowerCase(java.util.Locale.ROOT) + ".");
        }
        boolean fits = planCandidates.forPerson(caller).stream()
                .anyMatch(card -> card.id().equals(recipeId));
        if (!fits) {
            throw new InvalidInputException("This recipe does not fit your food preferences.");
        }
    }

    private Optional<MealPlan> find(AccountView caller, UUID familyGroupId, LocalDate weekStart) {
        return mealPlanRepository.findByOwnerUserIdAndFamilyGroupIdAndWeekStart(caller.id(), familyGroupId, weekStart);
    }

    private MealPlanView view(AccountView caller, UUID familyGroupId, LocalDate weekStart) {
        List<MealPlanEntry> entries = find(caller, familyGroupId, weekStart)
                .map(plan -> mealPlanEntryRepository.findAllByMealPlanIdOrderByPlanDateAscSlotAsc(plan.getId()))
                .orElse(List.of());
        return mealPlanViews.week(weekStart, planCalendar.isEditable(weekStart), entries, caller.id());
    }

    private void auditChange(
            AccountView caller, UUID familyGroupId, MealPlan plan, String change, LocalDate date, MealSlot slot) {
        // Which day and slot changed, never which recipe.
        auditService.record(
                AuditAction.PLAN_EDITED,
                caller.id(),
                familyGroupId,
                "meal_plan",
                plan.getId(),
                Map.of("change", change, "date", date.toString(), "slot", slot.name()));
        log.info("A meal plan was changed");
    }
}
