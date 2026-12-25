package com.poshanai.offering;

import java.time.DayOfWeek;
import java.util.List;
import java.util.UUID;

/** @param mealIds the planned meal first, then what it may be swapped for */
public record PlanCell(DayOfWeek weekday, MealCategory category, List<UUID> mealIds) {}
