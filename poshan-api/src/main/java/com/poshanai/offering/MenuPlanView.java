package com.poshanai.offering;

import com.poshanai.catalogue.DietTag;
import com.poshanai.partner.NutritionistView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** @param weeklyPriceCents all categories on all seven days for one person, without delivery */
public record MenuPlanView(
        UUID planId,
        UUID planVersionId,
        String market,
        String name,
        String goal,
        String description,
        @Schema(nullable = true) DietTag diet,
        Set<MealCategory> categories,
        LocalDate firstWeek,
        @Schema(nullable = true) LocalDate retiredFrom,
        NutritionistView nutritionist,
        int weeklyPriceCents,
        List<PlanSlotInput> slots,
        List<MealOffer> meals,
        List<DayNutrition> dailyNutrition) {}
