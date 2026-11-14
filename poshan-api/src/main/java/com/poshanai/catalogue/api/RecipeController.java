package com.poshanai.catalogue.api;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.PublishedRecipeView;
import com.poshanai.catalogue.RecipeBrowseService;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeFilter;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Published recipes, for everyone who is signed in. */
@RestController
@RequestMapping("/api/v1/recipes")
@RequiredArgsConstructor
class RecipeController {

    private final RecipeBrowseService recipeBrowseService;

    @GetMapping
    List<RecipeCardView> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) DietTag diet,
            @RequestParam(required = false) Integer maxMinutes) {
        return recipeBrowseService.search(new RecipeFilter(q, cuisine, diet, maxMinutes));
    }

    @GetMapping("/{recipeId}")
    PublishedRecipeView recipe(@PathVariable UUID recipeId) {
        return recipeBrowseService.get(recipeId);
    }
}
