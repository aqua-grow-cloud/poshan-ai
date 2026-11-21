package com.poshanai.mealplanning.internal;

import com.poshanai.ai.PlanCandidate;
import com.poshanai.ai.PlanSuggester;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeKind;
import com.poshanai.family.FamilyAccessService;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.MealSlot;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.PoshanProperties;
import com.poshanai.platform.TooManyRequestsException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything decided before the AI is asked: that the person may plan, that the AI is on, that they have plans left
 * today, which days and slots, and which recipes the AI may choose from. Reads only; the provider call that follows
 * happens outside any database transaction.
 */
@Component
@RequiredArgsConstructor
public class GenerationPreparation {

    private static final Set<MealSlot> DEFAULT_SLOTS = Set.of(MealSlot.LUNCH, MealSlot.DINNER);

    private final FamilyAccessService familyAccessService;
    private final PlanSuggester planSuggester;
    private final PlanCandidates planCandidates;
    private final PlanCalendar planCalendar;
    private final GenerationRunRepository generationRunRepository;
    private final PoshanProperties poshanProperties;

    @Transactional(readOnly = true)
    public GenerationContext prepare(AccountView caller, LocalDate anyDayOfWeek, Set<MealSlot> requestedSlots) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        LocalDate weekStart = PlanCalendar.mondayOf(anyDayOfWeek == null ? planCalendar.today() : anyDayOfWeek);
        planCalendar.requireEditable(weekStart);
        if (!planSuggester.available()) {
            throw new ExternalServiceException("AI planning is switched off.");
        }
        if (remainingToday(caller) <= 0) {
            throw new TooManyRequestsException("You have used all of today's AI plans. Try again tomorrow.");
        }

        List<String> slots = (requestedSlots == null || requestedSlots.isEmpty() ? DEFAULT_SLOTS : requestedSlots)
                .stream().sorted().map(MealSlot::name).toList();
        // Days that are over are not planned.
        LocalDate first = weekStart.isBefore(planCalendar.today()) ? planCalendar.today() : weekStart;
        List<LocalDate> days = Stream.iterate(first, day -> day.plusDays(1))
                .limit(weekStart.plusDays(7).toEpochDay() - first.toEpochDay())
                .toList();

        // The AI chooses among meals only: snack options and the rest are picked by hand.
        List<PlanCandidate> candidates = planCandidates.forPerson(caller).stream()
                .filter(card -> card.kind() == RecipeKind.MEAL)
                .map(GenerationPreparation::toCandidate)
                .toList();
        int meals = days.size() * slots.size();
        int needed = (meals + poshanProperties.ai().maxRepeats() - 1)
                / poshanProperties.ai().maxRepeats();
        if (candidates.size() < needed) {
            throw new InvalidInputException("Not enough recipes fit your food preferences to plan " + meals + " meals: "
                    + needed + " are needed and " + candidates.size() + " fit.");
        }
        return new GenerationContext(familyGroupId, weekStart, days, slots, candidates);
    }

    /** How many AI plans the person may still ask for today. */
    public int remainingToday(AccountView caller) {
        long used = generationRunRepository.countByOwnerUserIdAndCreatedAtGreaterThanEqual(
                caller.id(), planCalendar.startOfToday());
        return (int) Math.max(0, poshanProperties.ai().dailyLimit() - used);
    }

    private static PlanCandidate toCandidate(RecipeCardView card) {
        return new PlanCandidate(
                card.id(),
                card.name(),
                card.cuisine(),
                card.totalMinutes(),
                card.dietTags().stream().map(tag -> tag.name().toLowerCase()).toList());
    }
}
