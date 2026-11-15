package com.poshanai.mealplanning.internal;

import com.poshanai.catalogue.RecipeBrowseService;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeNutritionService;
import com.poshanai.mealplanning.MealPlanView;
import com.poshanai.mealplanning.PlanDayView;
import com.poshanai.mealplanning.PlanEntryView;
import com.poshanai.nutrition.NutritionResult;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Turns a week's stored entries into what the person sees: seven days, recipes as cards, day nutrition. */
@Component
@RequiredArgsConstructor
public class MealPlanViews {

    private final RecipeBrowseService recipeBrowseService;
    private final RecipeNutritionService recipeNutritionService;

    public MealPlanView week(LocalDate weekStart, boolean editable, List<MealPlanEntry> entries, UUID viewerUserId) {
        Map<UUID, RecipeCardView> cards = recipeBrowseService.cardsOf(
                entries.stream().map(MealPlanEntry::getRecipeId).distinct().toList(), viewerUserId);
        Map<LocalDate, List<MealPlanEntry>> byDate =
                entries.stream().collect(Collectors.groupingBy(MealPlanEntry::getPlanDate));
        List<PlanDayView> days = IntStream.range(0, 7)
                .mapToObj(offset -> day(
                        weekStart.plusDays(offset), byDate.getOrDefault(weekStart.plusDays(offset), List.of()), cards))
                .toList();
        return new MealPlanView(weekStart, editable, days);
    }

    private PlanDayView day(LocalDate date, List<MealPlanEntry> entries, Map<UUID, RecipeCardView> cards) {
        List<MealPlanEntry> ordered = entries.stream()
                .sorted(Comparator.comparing(MealPlanEntry::getSlot))
                .toList();
        List<PlanEntryView> views = ordered.stream()
                .map(entry -> {
                    RecipeCardView card = cards.get(entry.getRecipeId());
                    return new PlanEntryView(entry.getSlot(), card != null, card);
                })
                .toList();
        boolean everythingAvailable = !views.isEmpty() && views.stream().allMatch(PlanEntryView::available);
        NutritionResult nutrition = everythingAvailable
                ? recipeNutritionService.oneServingOfEach(
                        ordered.stream().map(MealPlanEntry::getRecipeId).toList())
                : null;
        return new PlanDayView(date, views, nutrition);
    }
}
