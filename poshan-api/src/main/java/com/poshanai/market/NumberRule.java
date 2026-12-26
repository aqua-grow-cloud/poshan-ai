package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * An official number partners state about themselves.
 *
 * @param name what it is called there
 * @param looks how it looks, in words; null where it can look like anything
 */
public record NumberRule(
        String name,
        String pattern,
        @Schema(nullable = true) String looks) {

    /** The number as we keep it. Spaces and small letters are forgiven where the number has none. */
    public String check(String input) {
        String typed = input == null ? "" : input.strip();
        return Stream.of(typed, typed.replaceAll("\\s", "").toUpperCase(Locale.ROOT))
                .filter(number -> number.matches(pattern))
                .findFirst()
                .orElseThrow(() -> new InvalidInputException("Please check the " + name + "."
                        + (looks == null ? "" : " It looks like this: " + looks + ".")));
    }
}
