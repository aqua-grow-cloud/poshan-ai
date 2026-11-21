package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.catalogue.RecipeKind;
import org.junit.jupiter.api.Test;

class MealSlotTest {

    @Test
    void mealsGoAnywhereAndSnackOptionsOnlyInTheSnackSlot() {
        for (MealSlot slot : MealSlot.values()) {
            assertThat(slot.accepts(RecipeKind.MEAL)).as("meal in " + slot).isTrue();
            assertThat(slot.accepts(RecipeKind.SNACK_OPTION))
                    .as("snack option in " + slot)
                    .isEqualTo(slot == MealSlot.SNACK);
        }
    }

    @Test
    void drinksAndSideDishesHaveNoSlotYet() {
        for (MealSlot slot : MealSlot.values()) {
            assertThat(slot.accepts(RecipeKind.DRINK)).isFalse();
            assertThat(slot.accepts(RecipeKind.SIDE_DISH)).isFalse();
        }
    }

    @Test
    void onlyASnackOptionMayHaveNoSteps() {
        assertThat(RecipeKind.SNACK_OPTION.needsSteps()).isFalse();
        assertThat(RecipeKind.MEAL.needsSteps()).isTrue();
        assertThat(RecipeKind.DRINK.needsSteps()).isTrue();
        assertThat(RecipeKind.SIDE_DISH.needsSteps()).isTrue();
    }
}
