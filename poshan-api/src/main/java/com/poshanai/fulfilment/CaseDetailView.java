package com.poshanai.fulfilment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record CaseDetailView(
        CaseView summary,
        boolean photoPresent,
        @Schema(nullable = true) SubstituteView suggestion,
        List<CaseMealView> meals) {}
