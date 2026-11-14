package com.poshanai.mealplanning.internal;

import com.poshanai.ai.PlanPick;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Checks the AI's answer. The AI only suggests; nothing it says is used until every rule holds: each requested day
 * and slot is filled exactly once, nothing else is planned, every recipe is one we offered, and none is used more than
 * allowed. Pure: it looks at the answer only.
 */
@Component
public class PlanValidator {

    /** Why an answer was refused: a fixed code for the record and a sentence for the retry. Never the model's text. */
    public record Problem(String code, String sentence) {}

    public Optional<Problem> firstProblem(
            List<PlanPick> picks, List<LocalDate> days, List<String> slots, Set<UUID> offered, int maxRepeats) {
        if (picks == null || picks.isEmpty()) {
            return Optional.of(new Problem("NO_PLAN", "You did not choose any recipe."));
        }
        Set<String> wanted = new HashSet<>();
        days.forEach(day -> slots.forEach(slot -> wanted.add(day + "/" + slot)));
        Set<String> filled = new HashSet<>();
        Map<UUID, Integer> uses = new HashMap<>();
        for (PlanPick pick : picks) {
            String where = pick.date() + "/" + pick.slot();
            if (!wanted.contains(where)) {
                return Optional.of(new Problem(
                        "UNEXPECTED_SLOT", "You chose a recipe for " + where + ", which was not asked for."));
            }
            if (!filled.add(where)) {
                return Optional.of(new Problem("DUPLICATE_SLOT", "You chose two recipes for " + where + "."));
            }
            if (!offered.contains(pick.recipeId())) {
                return Optional.of(new Problem(
                        "UNKNOWN_RECIPE", "The id " + pick.recipeId() + " is not in the list you were given."));
            }
            if (uses.merge(pick.recipeId(), 1, Integer::sum) > maxRepeats) {
                return Optional.of(new Problem(
                        "TOO_MANY_REPEATS",
                        "The recipe " + pick.recipeId() + " is used more than " + maxRepeats + " times."));
            }
        }
        for (String place : wanted) {
            if (!filled.contains(place)) {
                return Optional.of(new Problem("MISSING_SLOT", "You did not choose a recipe for " + place + "."));
            }
        }
        return Optional.empty();
    }
}
