package com.poshanai.catalogue;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.internal.Ingredient;
import com.poshanai.catalogue.internal.IngredientRepository;
import com.poshanai.catalogue.internal.Recipe;
import com.poshanai.catalogue.internal.RecipeLine;
import com.poshanai.catalogue.internal.RecipePublicationPolicy;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.catalogue.internal.RecipeViews;
import com.poshanai.identity.AccountView;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The operator's review of recipes: look at them, approve, publish, or send them back to draft. */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RecipeReviewService {

    private final CatalogueAccessService catalogueAccessService;
    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;
    private final RecipePublicationPolicy recipePublicationPolicy;
    private final RecipeViews recipeViews;
    private final AuditService auditService;
    private final Clock clock;

    /** @param status only recipes in this state, or null for all */
    @Transactional(readOnly = true)
    public List<RecipeSummaryView> list(AccountView caller, ReviewStatus status) {
        catalogueAccessService.requireOperator(caller);
        return status == null ? recipeRepository.summaries() : recipeRepository.summariesWithStatus(status);
    }

    @Transactional(readOnly = true)
    public RecipeDetailView detail(AccountView caller, UUID recipeId) {
        catalogueAccessService.requireOperator(caller);
        return recipeViews.detail(find(recipeId));
    }

    @Transactional
    public RecipeDetailView changeStatus(AccountView caller, UUID recipeId, ReviewStatus target) {
        catalogueAccessService.requireOperator(caller);
        Recipe recipe = find(recipeId);
        ReviewStatus before = recipe.getStatus();
        Set<DietTag> tags = Set.of();
        if (target == ReviewStatus.PUBLISHED) {
            List<UUID> ingredientIds = recipe.getLines().stream()
                    .map(RecipeLine::getIngredientId)
                    .distinct()
                    .toList();
            List<Ingredient> ingredients = ingredientRepository.findAllByIdIn(ingredientIds);
            tags = recipePublicationPolicy.checkAndDeriveTags(recipe, ingredients);
        }
        recipe.moveTo(target, caller.id(), tags, clock.instant());
        auditService.record(
                AuditAction.RECIPE_STATUS_CHANGED,
                caller.id(),
                null,
                "recipe",
                recipe.getId(),
                Map.of("key", recipe.getImportKey(), "from", before.name(), "to", target.name()));
        log.info("Recipe {} moved from {} to {}", recipe.getImportKey(), before, target);
        return recipeViews.detail(recipe);
    }

    private Recipe find(UUID recipeId) {
        return recipeRepository
                .findKnowledgeBaseById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
    }
}
