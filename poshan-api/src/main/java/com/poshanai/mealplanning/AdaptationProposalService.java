package com.poshanai.mealplanning;

import com.poshanai.ai.AdaptationRequest;
import com.poshanai.ai.PlanSuggester;
import com.poshanai.ai.PlanSuggestionException;
import com.poshanai.catalogue.AdaptationPreview;
import com.poshanai.catalogue.AdaptedRecipeService;
import com.poshanai.catalogue.IngredientSwap;
import com.poshanai.identity.AccountView;
import com.poshanai.mealplanning.internal.GenerationRecorder;
import com.poshanai.mealplanning.internal.ProposalContext;
import com.poshanai.mealplanning.internal.ProposalPreparation;
import com.poshanai.platform.ExternalServiceException;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Asks the AI how to adapt one recipe for a person and shows what that would do. The AI only suggests: its changes
 * are checked by the catalogue's rules, a refused answer is retried once with the problem stated, and nothing is
 * saved here. Saving is a separate step that checks everything again. Deliberately not transactional, like planning:
 * the provider call must not hold a database transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AdaptationProposalService {

    private static final int ATTEMPTS = 2;

    private final ProposalPreparation proposalPreparation;
    private final AdaptedRecipeService adaptedRecipeService;
    private final GenerationRecorder generationRecorder;
    private final PlanSuggester planSuggester;

    public AdaptationPreview propose(AccountView caller, UUID recipeId) {
        ProposalContext context = proposalPreparation.prepare(caller, recipeId);
        long started = System.nanoTime();
        String problem = null;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            List<IngredientSwap> swaps;
            try {
                swaps = planSuggester.suggestSwaps(request(context, problem)).stream()
                        .map(pick -> new IngredientSwap(pick.ingredientId(), pick.replacementId()))
                        .toList();
            } catch (PlanSuggestionException e) {
                generationRecorder.adaptationFinished(
                        caller,
                        context.familyGroupId(),
                        GenerationOutcome.PROVIDER_ERROR,
                        "PROVIDER_ERROR",
                        millisSince(started));
                log.warn("AI adaptation failed: {}", e.getMessage());
                throw new ExternalServiceException(
                        "The AI could not adapt this recipe this time. Please try again later.");
            }
            problem = adaptedRecipeService.problemWith(caller.id(), recipeId, swaps, context.criteria());
            if (problem == null) {
                generationRecorder.adaptationFinished(
                        caller, context.familyGroupId(), GenerationOutcome.SUCCESS, null, millisSince(started));
                log.info("An AI adaptation was accepted on attempt {}", attempt);
                return adaptedRecipeService.preview(caller.id(), recipeId, swaps, context.criteria());
            }
            log.warn("An AI adaptation was refused on attempt {}", attempt);
        }
        generationRecorder.adaptationFinished(
                caller, context.familyGroupId(), GenerationOutcome.REJECTED, "INVALID_SWAPS", millisSince(started));
        throw new ExternalServiceException(
                "The AI's changes did not pass our checks, so nothing was proposed. Please try again.");
    }

    private static AdaptationRequest request(ProposalContext context, String problem) {
        return new AdaptationRequest(
                context.inputs().recipeName(),
                context.inputs().conflicting().stream()
                        .map(line -> new AdaptationRequest.Line(line.ingredientId(), line.name(), line.grams()))
                        .toList(),
                context.inputs().allowedReplacements().stream()
                        .map(option -> new AdaptationRequest.Option(option.id(), option.name()))
                        .toList(),
                problem);
    }

    private static long millisSince(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
