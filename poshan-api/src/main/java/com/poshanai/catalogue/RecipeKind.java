package com.poshanai.catalogue;

/**
 * What a catalogue recipe is. A meal is cooked and eaten as a meal; a drink is an infusion or juice; a snack option
 * is something to eat when hungry, often a single food, so it may have no steps; a side dish goes with a meal.
 */
public enum RecipeKind {
    MEAL,
    DRINK,
    SNACK_OPTION,
    SIDE_DISH;

    /** Only a snack option may be published without steps: "a bowl of roasted moong dal" has nothing to cook. */
    public boolean needsSteps() {
        return this != SNACK_OPTION;
    }
}
