package com.poshanai.mealplanning.api;

import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.mealplanning.MealPlanService;
import com.poshanai.mealplanning.MealPlanView;
import com.poshanai.mealplanning.MealSlot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own meal plan. No id in the path: the owner is always the signed-in person. */
@RestController
@RequestMapping("/api/v1/me/meal-plan")
@RequiredArgsConstructor
class MealPlanController {

    record SetEntryRequest(
            @NotNull LocalDate date,
            @NotNull MealSlot slot,
            @NotNull UUID recipeId) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final MealPlanService mealPlanService;

    @GetMapping
    MealPlanView week(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week) {
        return mealPlanService.week(caller(authentication), week);
    }

    @GetMapping("/candidates")
    List<RecipeCardView> candidates(Authentication authentication) {
        return mealPlanService.candidates(caller(authentication));
    }

    @PutMapping("/entries")
    MealPlanView setEntry(Authentication authentication, @Valid @RequestBody SetEntryRequest request) {
        return mealPlanService.setEntry(caller(authentication), request.date(), request.slot(), request.recipeId());
    }

    @DeleteMapping("/entries")
    MealPlanView removeEntry(
            Authentication authentication,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam MealSlot slot) {
        return mealPlanService.removeEntry(caller(authentication), date, slot);
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
