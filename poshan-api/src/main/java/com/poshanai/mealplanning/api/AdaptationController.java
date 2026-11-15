package com.poshanai.mealplanning.api;

import com.poshanai.catalogue.AdaptableRecipeView;
import com.poshanai.catalogue.AdaptationPreview;
import com.poshanai.catalogue.IngredientSwap;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.mealplanning.AdaptationProposalService;
import com.poshanai.mealplanning.RecipeAdaptationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own adapted recipes. No id of another person anywhere: the owner is always the signed-in person. */
@RestController
@RequestMapping("/api/v1/me/adaptations")
@RequiredArgsConstructor
class AdaptationController {

    record SwapRequest(@NotNull UUID ingredientId, UUID replacementIngredientId) {}

    record ProposeRequest(@NotNull UUID recipeId) {}

    record SaveRequest(
            @NotNull UUID recipeId,
            @NotEmpty @Size(max = 60) List<@Valid @NotNull SwapRequest> swaps) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final RecipeAdaptationService recipeAdaptationService;
    private final AdaptationProposalService adaptationProposalService;

    @GetMapping
    List<RecipeCardView> mine(Authentication authentication) {
        return recipeAdaptationService.mine(caller(authentication));
    }

    @GetMapping("/candidates")
    List<AdaptableRecipeView> candidates(Authentication authentication) {
        return recipeAdaptationService.adaptable(caller(authentication));
    }

    /** Asks the AI how to adapt a recipe and shows what that would do. Saves nothing and counts as one AI use. */
    @PostMapping("/propose")
    AdaptationPreview propose(Authentication authentication, @Valid @RequestBody ProposeRequest request) {
        return adaptationProposalService.propose(caller(authentication), request.recipeId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RecipeCardView save(Authentication authentication, @Valid @RequestBody SaveRequest request) {
        List<IngredientSwap> swaps = request.swaps().stream()
                .map(swap -> new IngredientSwap(swap.ingredientId(), swap.replacementIngredientId()))
                .toList();
        return recipeAdaptationService.save(caller(authentication), request.recipeId(), swaps);
    }

    @DeleteMapping("/{recipeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Authentication authentication, @PathVariable UUID recipeId) {
        recipeAdaptationService.delete(caller(authentication), recipeId);
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
