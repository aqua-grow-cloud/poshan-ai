package com.poshanai.catalogue;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.internal.Ingredient;
import com.poshanai.catalogue.internal.IngredientRepository;
import com.poshanai.catalogue.internal.IngredientViews;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.identity.AccountView;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The operator's review of ingredients: look at them, approve, publish, or send them back to draft. */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class IngredientReviewService {

    private final CatalogueAccessService catalogueAccessService;
    private final IngredientRepository ingredientRepository;
    private final RecipeRepository recipeRepository;
    private final IngredientViews ingredientViews;
    private final AuditService auditService;
    private final Clock clock;

    /** @param status only ingredients in this state, or null for all */
    @Transactional(readOnly = true)
    public List<IngredientSummaryView> list(AccountView caller, ReviewStatus status) {
        catalogueAccessService.requireOperator(caller);
        return status == null ? ingredientRepository.summaries() : ingredientRepository.summariesWithStatus(status);
    }

    @Transactional(readOnly = true)
    public IngredientDetailView detail(AccountView caller, UUID ingredientId) {
        catalogueAccessService.requireOperator(caller);
        return ingredientViews.detail(find(ingredientId));
    }

    @Transactional
    public IngredientDetailView changeStatus(AccountView caller, UUID ingredientId, ReviewStatus target) {
        catalogueAccessService.requireOperator(caller);
        Ingredient ingredient = find(ingredientId);
        ReviewStatus before = ingredient.getStatus();
        if (before == ReviewStatus.PUBLISHED
                && target == ReviewStatus.DRAFT
                && recipeRepository.existsWithStatusUsingIngredient(ReviewStatus.PUBLISHED, ingredient.getId())) {
            throw new BusinessRuleViolationException(
                    "A published recipe uses this ingredient. Send that recipe back to draft first.");
        }
        ingredient.moveTo(target, caller.id(), clock.instant());
        auditService.record(
                AuditAction.INGREDIENT_STATUS_CHANGED,
                caller.id(),
                null,
                "ingredient",
                ingredient.getId(),
                Map.of("key", ingredient.getImportKey(), "from", before.name(), "to", target.name()));
        log.info("Ingredient {} moved from {} to {}", ingredient.getImportKey(), before, target);
        return ingredientViews.detail(ingredient);
    }

    private Ingredient find(UUID ingredientId) {
        return ingredientRepository
                .findById(ingredientId)
                .orElseThrow(() -> new ResourceNotFoundException("This ingredient does not exist."));
    }
}
