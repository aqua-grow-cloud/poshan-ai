package com.poshanai.offering.api;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MenuCriteria;
import com.poshanai.offering.MenuMealsView;
import com.poshanai.offering.MenuPlanView;
import com.poshanai.offering.MenuService;
import com.poshanai.offering.ReferenceView;
import com.poshanai.platform.ConditionalOnCommercial;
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

/** What can be ordered, for everybody. Works without signing in; a customer's own wishes apply when signed in. */
@RestController
@RequestMapping("/api/v1/menu")
@ConditionalOnCommercial
@RequiredArgsConstructor
class MenuController {

    private final CallerAccounts callerAccounts;
    private final MenuService menuService;

    @GetMapping("/meals")
    MenuMealsView menuMeals(
            Authentication authentication,
            @RequestParam String market,
            @RequestParam(required = false) String text,
            @RequestParam(required = false) MealCategory category,
            @RequestParam(required = false) DietTag diet,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) Set<Allergen> without,
            @RequestParam(required = false) Integer maxKcal,
            @RequestParam(required = false) Integer maxMinutes,
            @RequestParam(required = false) UUID nutritionistId) {
        return menuService.meals(
                authentication == null ? null : callerAccounts.of(authentication),
                market,
                new MenuCriteria(text, category, diet, cuisine, without, maxKcal, maxMinutes, nutritionistId));
    }

    @GetMapping("/meals/{mealId}")
    MealOffer menuMeal(@PathVariable UUID mealId) {
        return menuService.meal(mealId);
    }

    @GetMapping("/plans")
    List<MenuPlanView> menuPlans(@RequestParam String market, @RequestParam(required = false) String postcode) {
        return menuService.plans(market, postcode);
    }

    @GetMapping("/plans/{planId}")
    MenuPlanView menuPlan(@PathVariable UUID planId) {
        return menuService.plan(planId);
    }

    @GetMapping("/references")
    List<ReferenceView> menuReferences() {
        return menuService.references();
    }
}
