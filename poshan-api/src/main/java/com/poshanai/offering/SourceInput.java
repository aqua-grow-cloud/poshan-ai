package com.poshanai.offering;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Where a recipe comes from and what may be done with it, as declared by its author. */
public record SourceInput(
        @NotNull SourceType type,
        @Size(max = 200) @Schema(nullable = true) String title,
        @Size(max = 200) @Schema(nullable = true) String author,
        @Size(max = 500) @Schema(nullable = true) String link,
        @Size(max = 200) @Schema(nullable = true) String licence,
        @Schema(nullable = true) LocalDate licenceUntil,
        boolean licenceUnlimited,
        boolean commercialRights,
        boolean declared) {}
