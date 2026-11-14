package com.poshanai.catalogue.internal;

import java.util.Locale;

/** Turns what a person typed into a SQL LIKE pattern that matches anywhere, taking their % and _ literally. */
public final class LikePatterns {

    private LikePatterns() {}

    public static String containing(String text) {
        if (text == null || text.isBlank()) {
            return "%";
        }
        String escaped = text.strip()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
