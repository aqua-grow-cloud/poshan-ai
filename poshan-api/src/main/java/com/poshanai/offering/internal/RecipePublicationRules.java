package com.poshanai.offering.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** What still stands between a recipe and its publication. */
public final class RecipePublicationRules {

    private RecipePublicationRules() {}

    public static List<String> problems(RecipeVersion recipe, RecipeAnalysis analysis, LocalDate today) {
        List<String> problems = new ArrayList<>();
        if (recipe.getLines().isEmpty()) {
            problems.add("It has no ingredients");
        }
        if (recipe.getSteps().isEmpty()) {
            problems.add("It has no steps");
        }
        analysis.withoutGrams().forEach(name -> problems.add("Nobody has entered what this weighs: " + name));
        analysis.unpublished()
                .forEach(name -> problems.add("The allergens of this ingredient are not reviewed: " + name));
        if (!recipe.isRightsDeclared()) {
            problems.add("The statements about the source are not confirmed");
        }
        if (recipe.isForSale()) {
            recipe.missingRightOn(today).ifPresent(right -> problems.add("To sell it, this is missing: " + right));
            if (recipe.getStorage() == null || recipe.getMaxStorageCelsius() == null) {
                problems.add("The storage and its temperature are missing");
            }
            if (recipe.getShelfLifeDays() == null) {
                problems.add("The shelf life is missing");
            }
            if (recipe.getMinCoreCelsius() == null) {
                problems.add("The core temperature is missing");
            }
            if (recipe.getReheating() == null) {
                problems.add("The reheating instructions are missing");
            }
        }
        return problems;
    }
}
