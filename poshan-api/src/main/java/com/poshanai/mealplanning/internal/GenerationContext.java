package com.poshanai.mealplanning.internal;

import com.poshanai.ai.PlanCandidate;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** What one AI planning request is about, decided before any call to the provider. */
public record GenerationContext(
        UUID familyGroupId,
        LocalDate weekStart,
        List<LocalDate> days,
        List<String> slots,
        List<PlanCandidate> candidates) {}
