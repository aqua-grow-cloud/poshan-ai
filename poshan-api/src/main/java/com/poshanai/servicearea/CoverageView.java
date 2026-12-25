package com.poshanai.servicearea;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record CoverageView(
        String postcode,
        boolean covered,
        @Schema(nullable = true) UUID areaId) {}
