package com.poshanai.mealplanning;

import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.family.FamilyAccessService;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.internal.MealMoment;
import com.poshanai.mealplanning.internal.MealPlanEntryRepository;
import com.poshanai.mealplanning.internal.MealRecommender;
import com.poshanai.mealplanning.internal.PlanCalendar;
import com.poshanai.mealplanning.internal.PlanCandidates;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Suggests what a person could eat next, from the recipes that already fit their food preferences. Nothing is
 * stored and no AI is involved: the picks follow from the person, the day and what they planned lately.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class MealRecommendationService {

    private final FamilyAccessService familyAccessService;
    private final MealPlanEntryRepository mealPlanEntryRepository;
    private final PlanCandidates planCandidates;
    private final PlanCalendar planCalendar;

    /**
     * @param date the day to suggest for, or null for today (or tomorrow late in the evening when no slot is given)
     * @param slot the slot to suggest for, or null for the next one not yet filled
     */
    @Transactional(readOnly = true)
    public MealRecommendationView recommend(AccountView caller, LocalDate date, MealSlot slot) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        MealMoment next = planCalendar.nextMeal();
        LocalDate day = date != null ? date : slot != null ? planCalendar.today() : next.date();
        planCalendar.requireEditable(PlanCalendar.mondayOf(day));

        Set<MealSlot> filled = new HashSet<>(mealPlanEntryRepository.findFilledSlots(caller.id(), familyGroupId, day));
        MealSlot chosen =
                slot != null ? slot : firstFreeFrom(day.equals(next.date()) ? next.slot() : MealSlot.BREAKFAST, filled);

        List<RecipeCardView> fitting = planCandidates.forPerson(caller).stream()
                .filter(card -> chosen.accepts(card.kind()))
                .toList();
        Set<UUID> recent = new HashSet<>(mealPlanEntryRepository.findRecipeIdsPlanned(
                caller.id(),
                familyGroupId,
                day.minusDays(MealRecommender.RECENT_DAYS),
                day.plusDays(MealRecommender.RECENT_DAYS)));
        return new MealRecommendationView(
                day, chosen, filled.contains(chosen), MealRecommender.pick(fitting, recent, chosen, caller.id(), day));
    }

    /** The first slot from this one on that is empty; when the rest of the day is full, this slot itself. */
    private static MealSlot firstFreeFrom(MealSlot from, Set<MealSlot> filled) {
        List<MealSlot> order = PlanCalendar.DAY_ORDER;
        return order.subList(order.indexOf(from), order.size()).stream()
                .filter(candidate -> !filled.contains(candidate))
                .findFirst()
                .orElse(from);
    }
}
