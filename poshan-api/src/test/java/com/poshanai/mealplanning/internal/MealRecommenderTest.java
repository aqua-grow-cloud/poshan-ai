package com.poshanai.mealplanning.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.Difficulty;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.catalogue.RecipeKind;
import com.poshanai.mealplanning.MealSlot;
import com.poshanai.mealplanning.RecommendedMealView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class MealRecommenderTest {

    private static final UUID USER = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    private static RecipeCardView card(int n, int minutes, List<DietTag> tags) {
        return new RecipeCardView(
                UUID.fromString("00000000-0000-7000-8000-0000000001%02d".formatted(n)),
                "Recipe " + n,
                RecipeKind.MEAL,
                "North Indian",
                Difficulty.EASY,
                minutes,
                2,
                tags,
                BigDecimal.valueOf(400),
                false,
                null);
    }

    private static List<RecipeCardView> catalogue(int size) {
        return IntStream.range(0, size)
                .mapToObj(n -> card(n, 20, List.of(DietTag.VEGETARIAN)))
                .toList();
    }

    private static List<UUID> ids(List<RecommendedMealView> picks) {
        return picks.stream().map(pick -> pick.recipe().id()).toList();
    }

    @Test
    void atMostSixPicksAreReturned_andOnlyFromTheCandidates() {
        List<RecipeCardView> candidates = catalogue(20);

        List<RecommendedMealView> picks = MealRecommender.pick(candidates, Set.of(), MealSlot.LUNCH, USER, DAY);

        assertThat(picks).hasSize(MealRecommender.PICKS);
        assertThat(candidates.stream().map(RecipeCardView::id).toList()).containsAll(ids(picks));
    }

    @Test
    void fewerCandidatesThanPicksGivesThemAll_andNoCandidatesGivesNothing() {
        assertThat(MealRecommender.pick(catalogue(2), Set.of(), MealSlot.LUNCH, USER, DAY))
                .hasSize(2);
        assertThat(MealRecommender.pick(List.of(), Set.of(), MealSlot.LUNCH, USER, DAY))
                .isEmpty();
    }

    @Test
    void recipesPlannedLatelyComeAfterTheOthers() {
        List<RecipeCardView> candidates = catalogue(8);
        Set<UUID> recent = Set.of(candidates.get(0).id(), candidates.get(1).id());

        List<RecommendedMealView> picks = MealRecommender.pick(candidates, recent, MealSlot.DINNER, USER, DAY);

        assertThat(ids(picks)).doesNotContainAnyElementsOf(recent);
        List<RecommendedMealView> all =
                MealRecommender.pick(candidates.subList(0, 2), recent, MealSlot.DINNER, USER, DAY);
        assertThat(all).hasSize(2);
        assertThat(all.get(0).reasons()).contains("In your recent plans");
    }

    @Test
    void theOrderIsTheSameWithinADayAndDiffersBetweenDays() {
        List<RecipeCardView> candidates = catalogue(30);

        List<UUID> first = ids(MealRecommender.pick(candidates, Set.of(), MealSlot.LUNCH, USER, DAY));
        List<UUID> again = ids(MealRecommender.pick(candidates, Set.of(), MealSlot.LUNCH, USER, DAY));
        List<UUID> tomorrow = ids(MealRecommender.pick(candidates, Set.of(), MealSlot.LUNCH, USER, DAY.plusDays(1)));
        List<UUID> another = ids(MealRecommender.pick(
                candidates, Set.of(), MealSlot.LUNCH, UUID.fromString("00000000-0000-7000-8000-000000000002"), DAY));

        assertThat(again).isEqualTo(first);
        assertThat(tomorrow).isNotEqualTo(first);
        assertThat(another).isNotEqualTo(first);
    }

    @Test
    void quickRecipesComeFirstAtBreakfastOnly() {
        List<RecipeCardView> candidates = new java.util.ArrayList<>();
        IntStream.range(0, 10).forEach(n -> candidates.add(card(n, 90, List.of())));
        IntStream.range(10, 14).forEach(n -> candidates.add(card(n, 15, List.of())));

        List<RecommendedMealView> breakfast = MealRecommender.pick(candidates, Set.of(), MealSlot.BREAKFAST, USER, DAY);
        List<RecommendedMealView> dinner = MealRecommender.pick(candidates, Set.of(), MealSlot.DINNER, USER, DAY);

        assertThat(breakfast.subList(0, 4))
                .allSatisfy(pick -> assertThat(pick.recipe().totalMinutes()).isEqualTo(15));
        assertThat(dinner.stream().filter(pick -> pick.recipe().totalMinutes() == 15))
                .hasSizeLessThan(4);
    }

    @Test
    void reasonsAreFixedTextFromTheRecipeCard() {
        RecipeCardView vegan = card(1, 25, List.of(DietTag.VEGETARIAN, DietTag.VEGAN));

        List<String> reasons = MealRecommender.pick(List.of(vegan), Set.of(), MealSlot.LUNCH, USER, DAY)
                .get(0)
                .reasons();

        assertThat(reasons).containsExactly("Vegetarian", "Vegan", "25 min", "Not in your recent plans");
    }

    @Test
    void theNextMealFollowsTheTimeOfDay() {
        assertThat(PlanCalendar.mealAt(DAY, LocalTime.of(7, 0)).slot()).isEqualTo(MealSlot.BREAKFAST);
        assertThat(PlanCalendar.mealAt(DAY, LocalTime.of(10, 29)).slot()).isEqualTo(MealSlot.BREAKFAST);
        assertThat(PlanCalendar.mealAt(DAY, LocalTime.of(10, 30)).slot()).isEqualTo(MealSlot.LUNCH);
        assertThat(PlanCalendar.mealAt(DAY, LocalTime.of(15, 0)).slot()).isEqualTo(MealSlot.SNACK);
        assertThat(PlanCalendar.mealAt(DAY, LocalTime.of(17, 0)).slot()).isEqualTo(MealSlot.DINNER);
        MealMoment late = PlanCalendar.mealAt(DAY, LocalTime.of(21, 0));
        assertThat(late.slot()).isEqualTo(MealSlot.BREAKFAST);
        assertThat(late.date()).isEqualTo(DAY.plusDays(1));
    }

    @Test
    void theNextFreeSlotSkipsFilledOnesAndSnacksUnlessTheClockPointsAtSnack() {
        assertThat(MealRecommender.nextFreeSlot(MealSlot.BREAKFAST, Set.of(MealSlot.BREAKFAST)))
                .isEqualTo(MealSlot.LUNCH);
        assertThat(MealRecommender.nextFreeSlot(MealSlot.LUNCH, Set.of(MealSlot.LUNCH)))
                .isEqualTo(MealSlot.DINNER);
        assertThat(MealRecommender.nextFreeSlot(MealSlot.SNACK, Set.of())).isEqualTo(MealSlot.SNACK);
        assertThat(MealRecommender.nextFreeSlot(MealSlot.SNACK, Set.of(MealSlot.SNACK)))
                .isEqualTo(MealSlot.DINNER);
        // Everything left is full: stay on the slot the clock points at.
        assertThat(MealRecommender.nextFreeSlot(MealSlot.LUNCH, Set.of(MealSlot.LUNCH, MealSlot.DINNER)))
                .isEqualTo(MealSlot.LUNCH);
    }
}
