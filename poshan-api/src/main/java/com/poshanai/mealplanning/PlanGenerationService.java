package com.poshanai.mealplanning;

import com.poshanai.ai.PlanPick;
import com.poshanai.ai.PlanRequest;
import com.poshanai.ai.PlanSuggester;
import com.poshanai.ai.PlanSuggestionException;
import com.poshanai.family.FamilyAccessService;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.internal.GenerationContext;
import com.poshanai.mealplanning.internal.GenerationPreparation;
import com.poshanai.mealplanning.internal.GenerationRecorder;
import com.poshanai.mealplanning.internal.PlanValidator;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.PoshanProperties;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Lets the AI plan a person's week. The AI only suggests: recipes come from a list we filtered by the person's
 * preferences, the answer is checked by {@link PlanValidator}, a refused answer is retried once, and if it still
 * fails nothing is saved. Deliberately not transactional: the provider call is a network call and must not hold a
 * database transaction; each database step runs in its own.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PlanGenerationService {

    private static final int ATTEMPTS = 2;

    private final FamilyAccessService familyAccessService;
    private final GenerationPreparation generationPreparation;
    private final GenerationRecorder generationRecorder;
    private final PlanValidator planValidator;
    private final PlanSuggester planSuggester;
    private final PoshanProperties poshanProperties;
    private final MealPlanService mealPlanService;

    public AiPlanningStatusView status(AccountView caller) {
        familyAccessService.requireMember(caller);
        return new AiPlanningStatusView(planSuggester.available(), generationPreparation.remainingToday(caller));
    }

    /** Plans the person's week (from today on, for the current week) in the requested slots and returns the week. */
    public MealPlanView generate(AccountView caller, LocalDate anyDayOfWeek, Set<MealSlot> slots) {
        GenerationContext context = generationPreparation.prepare(caller, anyDayOfWeek, slots);
        Set<java.util.UUID> offered = new HashSet<>();
        context.candidates().forEach(candidate -> offered.add(candidate.id()));
        int maxRepeats = poshanProperties.ai().maxRepeats();

        long started = System.nanoTime();
        String problem = null;
        String lastCode = "NO_PLAN";
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            List<PlanPick> picks;
            try {
                picks = planSuggester.suggest(
                        new PlanRequest(context.candidates(), context.days(), context.slots(), maxRepeats, problem));
            } catch (PlanSuggestionException e) {
                generationRecorder.failed(
                        caller, context, GenerationOutcome.PROVIDER_ERROR, "PROVIDER_ERROR", millisSince(started));
                log.warn("AI planning failed: {}", e.getMessage());
                throw new ExternalServiceException(
                        "The AI could not plan your week this time. Please try again later.");
            }
            Optional<PlanValidator.Problem> refused =
                    planValidator.firstProblem(picks, context.days(), context.slots(), offered, maxRepeats);
            if (refused.isEmpty()) {
                generationRecorder.succeeded(caller, context, picks, millisSince(started));
                log.info("An AI plan was accepted on attempt {}", attempt);
                return mealPlanService.week(caller, context.weekStart());
            }
            problem = refused.get().sentence();
            lastCode = refused.get().code();
            log.warn("An AI plan was refused on attempt {}: {}", attempt, lastCode);
        }
        generationRecorder.failed(caller, context, GenerationOutcome.REJECTED, lastCode, millisSince(started));
        throw new ExternalServiceException(
                "The AI's plan did not pass our checks, so nothing was saved. Please try again.");
    }

    private static long millisSince(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
