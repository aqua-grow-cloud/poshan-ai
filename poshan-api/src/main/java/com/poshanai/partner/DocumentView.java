package com.poshanai.partner;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

public record DocumentView(
        UUID id,
        DocumentType type,
        String fileName,
        LocalDate issuedOn,
        @Schema(nullable = true) LocalDate expiresOn,
        @Schema(nullable = true) CheckResult result,
        @Schema(nullable = true) LocalDate validUntil) {}
