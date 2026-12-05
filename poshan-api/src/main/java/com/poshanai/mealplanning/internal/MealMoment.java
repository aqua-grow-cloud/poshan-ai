package com.poshanai.mealplanning.internal;

import com.poshanai.mealplanning.MealSlot;
import java.time.LocalDate;

/** A day and the slot of it that comes next. */
public record MealMoment(LocalDate date, MealSlot slot) {}
