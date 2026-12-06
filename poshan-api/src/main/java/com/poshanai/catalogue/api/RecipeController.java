package com.poshanai.catalogue.api;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.PublishedRecipeView;
import com.poshanai.catalogue.RecipeBrowseService;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeFilter;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Published recipes for everyone who is signed in, and a person's own adapted recipes for that person only. */
@RestController
@RequestMapping("/api/v1/recipes")
@RequiredArgsConstructor
class RecipeController {

    private final RecipeBrowseService recipeBrowseService;
    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;

    @GetMapping
    List<RecipeCardView> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) DietTag diet,
            @RequestParam(required = false) Integer maxMinutes,
            @RequestParam(required = false) UUID category,
            @RequestParam(required = false) Set<UUID> attribute) {
        return recipeBrowseService.search(new RecipeFilter(q, cuisine, diet, maxMinutes, category, attribute));
    }

    @GetMapping("/{recipeId}")
    PublishedRecipeView recipe(Authentication authentication, @PathVariable UUID recipeId) {
        // A published recipe is for everyone; a person's own adapted recipe only for that person.
        UUID viewer = userAccountService
                .find(currentUserMapper.toCurrentUser(authentication))
                .id();
        return recipeBrowseService.get(recipeId, viewer);
    }
}
