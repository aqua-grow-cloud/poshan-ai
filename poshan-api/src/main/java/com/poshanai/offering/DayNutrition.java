package com.poshanai.offering;

import com.poshanai.nutrition.Nutrient;
import com.poshanai.nutrition.Nutrients;
import java.time.DayOfWeek;
import java.util.List;

/** @param missing nutrients that cannot be totalled because a meal lacks the value */
public record DayNutrition(int week, DayOfWeek weekday, Nutrients total, List<Nutrient> missing) {}
