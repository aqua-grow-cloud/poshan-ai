package com.poshanai.mealplanning;

import java.time.LocalDate;
import java.util.List;

/** A week, Monday to Sunday. {@code editable} is false for weeks that are over. */
public record MealPlanView(LocalDate weekStart, boolean editable, List<PlanDayView> days) {}
