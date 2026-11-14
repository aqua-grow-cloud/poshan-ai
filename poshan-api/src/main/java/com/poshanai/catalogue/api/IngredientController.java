package com.poshanai.catalogue.api;

import com.poshanai.catalogue.IngredientLookupService;
import com.poshanai.catalogue.IngredientOptionView;
import com.poshanai.catalogue.RecipeBrowseService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Pickers for signed-in people: published ingredient names and the cuisines of published recipes. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
class IngredientController {

    private final IngredientLookupService ingredientLookupService;
    private final RecipeBrowseService recipeBrowseService;

    @GetMapping("/ingredients")
    List<IngredientOptionView> ingredients(@RequestParam(required = false) String q) {
        return ingredientLookupService.searchPublished(q);
    }

    @GetMapping("/cuisines")
    List<String> cuisines() {
        return recipeBrowseService.cuisines();
    }
}
