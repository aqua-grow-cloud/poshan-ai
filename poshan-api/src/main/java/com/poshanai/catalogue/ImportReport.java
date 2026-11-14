package com.poshanai.catalogue;

import java.util.List;

/** What an import did, or why it did nothing: a file is applied whole or not at all. */
public record ImportReport(
        boolean applied,
        int ingredientsCreated,
        int ingredientsUpdated,
        int recipesCreated,
        int recipesUpdated,
        List<String> problems) {

    public static ImportReport refused(List<String> problems) {
        return new ImportReport(false, 0, 0, 0, 0, List.copyOf(problems));
    }

    public static ImportReport applied(
            int ingredientsCreated, int ingredientsUpdated, int recipesCreated, int recipesUpdated) {
        return new ImportReport(
                true, ingredientsCreated, ingredientsUpdated, recipesCreated, recipesUpdated, List.of());
    }
}
