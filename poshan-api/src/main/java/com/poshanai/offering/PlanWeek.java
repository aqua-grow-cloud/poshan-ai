package com.poshanai.offering;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** What a plan serves in one service week. */
public record PlanWeek(
        UUID planId,
        UUID planVersionId,
        String market,
        String planName,
        Set<MealCategory> categories,
        List<PlanCell> cells) {}
