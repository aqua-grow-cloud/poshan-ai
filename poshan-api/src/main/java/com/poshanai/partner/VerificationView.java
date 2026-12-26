package com.poshanai.partner;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** @param ibanEnding the last four characters only; the full number is never shown again */
public record VerificationView(
        UUID id,
        UUID organisationId,
        String organisationName,
        String market,
        OrganisationType type,
        @Schema(nullable = true) UUID kitchenId,
        @Schema(nullable = true) String kitchenName,
        VerificationStatus status,
        @Schema(nullable = true) String reason,
        @Schema(nullable = true) Instant decidedAt,
        @Schema(nullable = true) String legalName,
        @Schema(nullable = true) String taxNumber,
        @Schema(nullable = true) String ibanEnding,
        @Schema(nullable = true) String publicTitle,
        @Schema(nullable = true) String qualification,
        @Schema(nullable = true) String issuer,
        @Schema(nullable = true) Vehicle vehicle,
        boolean insulatedTransport,
        List<DocumentView> documents,
        Set<DocumentType> missingDocuments) {}
