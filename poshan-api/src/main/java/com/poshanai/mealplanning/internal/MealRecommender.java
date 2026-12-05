package com.poshanai.mealplanning.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.RecipeCardView;
import com.poshanai.mealplanning.MealSlot;
import com.poshanai.mealplanning.RecommendedMealView;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Orders recipes that already fit a person. Pure: no clock, no database, no AI. Recipes the person has not planned
 * lately come first; at breakfast the quicker ones come before the slower ones; the rest is shuffled by a value
 * that depends only on the person, the day and the recipe, so a day's picks stay the same and tomorrow's differ.
 */
public final class MealRecommender {

    public static final int PICKS = 6;
    /** How far around the day a planned recipe counts as recent. */
    public static final int RECENT_DAYS = 14;

    private static final int QUICK_BREAKFAST_MINUTES = 30;

    private MealRecommender() {}

    public static List<RecommendedMealView> pick(
            List<RecipeCardView> candidates, Set<UUID> recent, MealSlot slot, UUID userId, LocalDate date) {
        Comparator<RecipeCardView> order = Comparator.comparingInt(
                        (RecipeCardView card) -> recent.contains(card.id()) ? 1 : 0)
                .thenComparingInt(
                        card -> slot == MealSlot.BREAKFAST && card.totalMinutes() > QUICK_BREAKFAST_MINUTES ? 1 : 0)
                .thenComparing(card -> shuffleKey(userId, date, card.id()))
                .thenComparing(RecipeCardView::id);
        return candidates.stream()
                .sorted(order)
                .limit(PICKS)
                .map(card -> new RecommendedMealView(card, reasons(card, recent.contains(card.id()))))
                .toList();
    }

    /**
     * A value that looks random but is the same for the same person, day and recipe. A plain sum of hash codes would
     * move every recipe by the same amount and never change the order, so the three are mixed through MD5.
     */
    private static UUID shuffleKey(UUID userId, LocalDate date, UUID recipeId) {
        return UUID.nameUUIDFromBytes((userId + "|" + date + "|" + recipeId).getBytes(StandardCharsets.UTF_8));
    }

    private static List<String> reasons(RecipeCardView card, boolean recent) {
        List<String> reasons = new ArrayList<>();
        for (DietTag tag : card.dietTags()) {
            reasons.add(tag.name().charAt(0) + tag.name().substring(1).toLowerCase(Locale.ROOT));
        }
        reasons.add(card.totalMinutes() + " min");
        reasons.add(recent ? "In your recent plans" : "Not in your recent plans");
        return List.copyOf(reasons);
    }
}
