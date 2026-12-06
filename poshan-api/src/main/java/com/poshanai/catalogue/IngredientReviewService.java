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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    private static final int MAX_PROBLEMS_SHOWN = 5;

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
        String blocker = blocker(ingredient, target);
        if (blocker != null) {
            throw new BusinessRuleViolationException(blocker);
        }
        move(caller, ingredient, target);
        return ingredientViews.detail(ingredient);
    }

    /**
     * Moves several ingredients one step, all or none: if any of them cannot make the move, nothing changes and the
     * answer names the ones that cannot. The rules are those of {@link #changeStatus}.
     */
    @Transactional
    public List<IngredientSummaryView> changeStatuses(
            AccountView caller, Set<UUID> ingredientIds, ReviewStatus target) {
        catalogueAccessService.requireOperator(caller);
        List<Ingredient> ingredients = ingredientRepository.findAllByIdIn(ingredientIds);
        if (ingredients.size() != ingredientIds.size()) {
            throw new ResourceNotFoundException("Some of these ingredients do not exist.");
        }
        List<String> problems = ingredients.stream()
                .map(ingredient -> Optional.ofNullable(blocker(ingredient, target))
                        .map(reason -> "'" + ingredient.getName() + "': " + reason))
                .flatMap(Optional::stream)
                .toList();
        if (!problems.isEmpty()) {
            String shown = String.join(" ", problems.subList(0, Math.min(problems.size(), MAX_PROBLEMS_SHOWN)));
            String more = problems.size() > MAX_PROBLEMS_SHOWN
                    ? " And " + (problems.size() - MAX_PROBLEMS_SHOWN) + " more."
                    : "";
            throw new BusinessRuleViolationException("Nothing was changed. " + shown + more);
        }
        ingredients.forEach(ingredient -> move(caller, ingredient, target));
        return ingredients.stream()
                .sorted(Comparator.comparing(Ingredient::getName))
                .map(ingredient -> new IngredientSummaryView(
                        ingredient.getId(),
                        ingredient.getImportKey(),
                        ingredient.getName(),
                        ingredient.getStatus(),
                        ingredient.getDietClass()))
                .toList();
    }

    /** Why this ingredient cannot go to the target state, or null when it can. */
    private String blocker(Ingredient ingredient, ReviewStatus target) {
        if (!ingredient.getStatus().canMoveTo(target)) {
            return "An ingredient cannot go from " + ingredient.getStatus() + " to " + target + ".";
        }
        if (ingredient.getStatus() == ReviewStatus.PUBLISHED
                && target == ReviewStatus.DRAFT
                && recipeRepository.existsWithStatusUsingIngredient(ReviewStatus.PUBLISHED, ingredient.getId())) {
            return "A published recipe uses this ingredient. Send that recipe back to draft first.";
        }
        return null;
    }

    private void move(AccountView caller, Ingredient ingredient, ReviewStatus target) {
        ReviewStatus before = ingredient.getStatus();
        ingredient.moveTo(target, caller.id(), clock.instant());
        auditService.record(
                AuditAction.INGREDIENT_STATUS_CHANGED,
                caller.id(),
                null,
                "ingredient",
                ingredient.getId(),
                Map.of("key", ingredient.getImportKey(), "from", before.name(), "to", target.name()));
        log.info("Ingredient {} moved from {} to {}", ingredient.getImportKey(), before, target);
    }

    private Ingredient find(UUID ingredientId) {
        return ingredientRepository
                .findById(ingredientId)
                .orElseThrow(() -> new ResourceNotFoundException("This ingredient does not exist."));
    }
}
