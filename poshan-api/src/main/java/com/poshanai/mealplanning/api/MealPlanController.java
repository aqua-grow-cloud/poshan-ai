package com.poshanai.mealplanning.api;

import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import com.poshanai.mealplanning.AiPlanningStatusView;
import com.poshanai.mealplanning.MealPlanService;
import com.poshanai.mealplanning.MealPlanView;
import com.poshanai.mealplanning.MealRecommendationService;
import com.poshanai.mealplanning.MealRecommendationView;
import com.poshanai.mealplanning.MealSlot;
import com.poshanai.mealplanning.PlanGenerationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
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

    /** @param week any day of the week to plan, or null for the current week; slots default to lunch and dinner */
    record GenerateRequest(LocalDate week, @Size(max = 4) Set<MealSlot> slots) {}

    record SetEntryRequest(
            @NotNull LocalDate date,
            @NotNull MealSlot slot,
            @NotNull UUID recipeId) {}

    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final MealPlanService mealPlanService;
    private final PlanGenerationService planGenerationService;
    private final MealRecommendationService mealRecommendationService;

    @GetMapping
    MealPlanView week(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week) {
        return mealPlanService.week(caller(authentication), week);
    }

    @GetMapping("/candidates")
    List<RecipeCardView> candidates(Authentication authentication, @RequestParam(required = false) MealSlot slot) {
        return mealPlanService.candidates(caller(authentication), slot);
    }

    /** What to eat next: the next free slot of today by default, or the given day and slot. */
    @GetMapping("/recommendations")
    MealRecommendationView recommendations(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) MealSlot slot) {
        return mealRecommendationService.recommend(caller(authentication), date, slot);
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

    @GetMapping("/ai")
    AiPlanningStatusView aiStatus(Authentication authentication) {
        return planGenerationService.status(caller(authentication));
    }

    /** Lets the AI plan the week; replaces what was planned in the chosen slots on the days it plans. */
    @PostMapping("/generate")
    MealPlanView generate(Authentication authentication, @Valid @RequestBody GenerateRequest request) {
        return planGenerationService.generate(caller(authentication), request.week(), request.slots());
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
