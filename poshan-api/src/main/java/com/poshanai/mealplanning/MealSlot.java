package com.poshanai.mealplanning;

import com.poshanai.catalogue.RecipeKind;

public enum MealSlot {
    BREAKFAST,
    LUNCH,
    DINNER,
    SNACK;

    /** The one place that says what may be planned where: meals anywhere, snack options only in the snack slot. */
    public boolean accepts(RecipeKind kind) {
        return switch (kind) {
            case MEAL -> true;
            case SNACK_OPTION -> this == SNACK;
            case DRINK, SIDE_DISH -> false; // browse-only until drinks and side dishes have a place in a plan
        };
    }
}
