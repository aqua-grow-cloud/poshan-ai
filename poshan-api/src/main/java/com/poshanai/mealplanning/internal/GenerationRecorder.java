package com.poshanai.mealplanning.internal;

import com.poshanai.ai.PlanPick;
import com.poshanai.ai.PlanSuggester;
import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.GenerationKind;
import com.poshanai.mealplanning.GenerationOutcome;
import com.poshanai.platform.Ids;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Writes the result of an AI planning request: the accepted picks into the plan, and always a record of the run. */
@Component
@RequiredArgsConstructor
public class GenerationRecorder {

    private final MealPlanRepository mealPlanRepository;
    private final MealPlanEntryRepository mealPlanEntryRepository;
    private final GenerationRunRepository generationRunRepository;
    private final PlanSuggester planSuggester;
    private final AuditService auditService;
    private final Clock clock;

    /** Puts the validated picks in the person's plan, replacing what was in those slots, in one transaction. */
    @Transactional
    public void succeeded(AccountView caller, GenerationContext context, List<PlanPick> picks, long durationMs) {
        var now = clock.instant();
        mealPlanRepository.insertIfAbsent(Ids.newId(), caller.id(), context.familyGroupId(), context.weekStart(), now);
        UUID planId = mealPlanRepository
                .findByOwnerUserIdAndFamilyGroupIdAndWeekStart(
                        caller.id(), context.familyGroupId(), context.weekStart())
                .orElseThrow(() -> new IllegalStateException("The plan was just created and must exist."))
                .getId();
        for (PlanPick pick : picks) {
            mealPlanEntryRepository.upsert(Ids.newId(), planId, pick.date(), pick.slot(), pick.recipeId(), now);
        }
        record(caller, context, GenerationOutcome.SUCCESS, null, durationMs);
        // The audit row says that a plan was generated, for which week and meals, never which recipes.
        auditService.record(
                AuditAction.PLAN_GENERATED,
                caller.id(),
                context.familyGroupId(),
                "meal_plan",
                planId,
                Map.of(
                        "week", context.weekStart().toString(),
                        "slots", String.join(",", context.slots()),
                        "meals", String.valueOf(picks.size()),
                        "provider", planSuggester.provider()));
    }

    @Transactional
    public void failed(
            AccountView caller, GenerationContext context, GenerationOutcome outcome, String reason, long durationMs) {
        record(caller, context, outcome, reason, durationMs);
    }

    /** An AI request to propose changes to a recipe: recorded and counted, never any content. */
    @Transactional
    public void adaptationFinished(
            AccountView caller, UUID familyGroupId, GenerationOutcome outcome, String reason, long durationMs) {
        generationRunRepository.save(GenerationRun.finished(
                caller.id(),
                familyGroupId,
                null,
                GenerationKind.ADAPTATION,
                planSuggester.provider(),
                planSuggester.model(),
                outcome,
                reason,
                durationMs,
                clock.instant()));
    }

    private void record(
            AccountView caller, GenerationContext context, GenerationOutcome outcome, String reason, long durationMs) {
        generationRunRepository.save(GenerationRun.finished(
                caller.id(),
                context.familyGroupId(),
                context.weekStart(),
                GenerationKind.PLAN,
                planSuggester.provider(),
                planSuggester.model(),
                outcome,
                reason,
                durationMs,
                clock.instant()));
    }
}
