package com.poshanai.mealplanning.internal;

import com.poshanai.ai.PlanSuggester;
import com.poshanai.catalogue.AdaptedRecipeService;
import com.poshanai.catalogue.RecipeCriteria;
import com.poshanai.family.FamilyAccessService;
import com.poshanai.identity.AccountView;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.TooManyRequestsException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything decided before the AI is asked about a recipe: that the person may, that the AI is on, that they have
 * uses left today, and what the recipe and its replacements are. Reads only; the provider call that follows happens
 * outside any database transaction.
 */
@Component
@RequiredArgsConstructor
public class ProposalPreparation {

    private final FamilyAccessService familyAccessService;
    private final PlanSuggester planSuggester;
    private final PlanCandidates planCandidates;
    private final GenerationPreparation generationPreparation;
    private final AdaptedRecipeService adaptedRecipeService;

    @Transactional(readOnly = true)
    public ProposalContext prepare(AccountView caller, UUID recipeId) {
        UUID familyGroupId = familyAccessService.requireMember(caller).id();
        if (!planSuggester.available()) {
            throw new ExternalServiceException("AI planning is switched off.");
        }
        if (generationPreparation.remainingToday(caller) <= 0) {
            throw new TooManyRequestsException("You have used all of today's AI plans. Try again tomorrow.");
        }
        RecipeCriteria criteria = planCandidates.criteriaFor(caller);
        return new ProposalContext(
                familyGroupId, criteria, adaptedRecipeService.inputsFor(caller.id(), recipeId, criteria));
    }
}
