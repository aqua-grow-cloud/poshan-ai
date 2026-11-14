package com.poshanai.ai;

import java.time.LocalDate;
import java.util.List;

/**
 * What to plan: one recipe for every listed day and slot, chosen from the candidates, none more than
 * {@code maxRepeats} times.
 *
 * @param slots slot names such as LUNCH or DINNER
 * @param problemWithLastAnswer why the previous answer was refused, or null on the first try
 */
public record PlanRequest(
        List<PlanCandidate> candidates,
        List<LocalDate> days,
        List<String> slots,
        int maxRepeats,
        String problemWithLastAnswer) {}
