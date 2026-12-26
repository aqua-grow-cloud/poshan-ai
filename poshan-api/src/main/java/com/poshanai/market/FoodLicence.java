package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The licence number a market wants to see on food.
 *
 * @param name what it is called, as it stands inside a sentence
 * @param label what stands before the number on a label
 * @param looks how the number looks, in words
 * @param own our own number; null as long as we have none
 */
public record FoodLicence(
        String name,
        String label,
        String pattern,
        String looks,
        @Schema(nullable = true) String own) {

    /** The number as we keep it. Spaces are forgiven. */
    public String check(String input) {
        String number = input == null ? "" : input.replaceAll("\\s", "");
        if (!number.matches(pattern)) {
            throw new InvalidInputException("The " + name + " has " + looks + ".");
        }
        return number;
    }
}
