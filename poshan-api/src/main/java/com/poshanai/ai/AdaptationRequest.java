package com.poshanai.ai;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * What to change in one recipe so that it fits a person: for each conflicting ingredient, choose one of the allowed
 * replacements or leave it out. The AI sees this recipe's name, its conflicting ingredients and the allowed
 * replacements, nothing about the person: not who they are, not their other ingredients to avoid, not other recipes.
 *
 * @param problemWithLastAnswer why the previous answer was refused, or null on the first try
 */
public record AdaptationRequest(
        String recipeName, List<Line> conflicting, List<Option> allowedReplacements, String problemWithLastAnswer) {

    /** An ingredient of the recipe that has to change, with how much of it there is. */
    public record Line(UUID ingredientId, String name, BigDecimal grams) {}

    /** An ingredient that may be used instead. */
    public record Option(UUID ingredientId, String name) {}
}
