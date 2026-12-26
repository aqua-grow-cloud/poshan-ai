package com.poshanai.ordering.internal;

import com.poshanai.ordering.MealStatus;
import java.time.LocalDate;
import java.util.UUID;

/** How many meals of one day, kitchen and state there are. */
public record MealCount(LocalDate day, UUID kitchenId, MealStatus status, long meals) {}
