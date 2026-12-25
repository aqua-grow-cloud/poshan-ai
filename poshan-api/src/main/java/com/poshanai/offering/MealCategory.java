package com.poshanai.offering;

import com.poshanai.settings.BusinessParameter;

public enum MealCategory {
    BREAKFAST(BusinessParameter.MEAL_TIME_BREAKFAST),
    MORNING_DRINK(BusinessParameter.MEAL_TIME_MORNING_DRINK),
    LUNCH(BusinessParameter.MEAL_TIME_LUNCH),
    AFTERNOON_SNACK(BusinessParameter.MEAL_TIME_AFTERNOON_SNACK),
    DINNER(BusinessParameter.MEAL_TIME_DINNER);

    private final BusinessParameter time;

    MealCategory(BusinessParameter time) {
        this.time = time;
    }

    /** The parameter that says when this meal is eaten. */
    public BusinessParameter time() {
        return time;
    }
}
