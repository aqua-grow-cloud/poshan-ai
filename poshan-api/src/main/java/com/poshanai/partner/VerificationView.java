package com.poshanai.partner;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * @param accountEnding the last four characters only; the full number is never shown again
 * @param foodLicence of a kitchen, in countries that ask for the number on a label
 * @param bankCode which branch of which bank, in countries without an IBAN
 */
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
        @Schema(nullable = true) String salesTaxNumber,
        @Schema(nullable = true) String accountEnding,
        @Schema(nullable = true) String bankCode,
        @Schema(nullable = true) String foodLicence,
        @Schema(nullable = true) String publicTitle,
        @Schema(nullable = true) String qualification,
        @Schema(nullable = true) String issuer,
        @Schema(nullable = true) Vehicle vehicle,
        boolean insulatedTransport,
        List<DocumentView> documents,
        Set<DocumentType> missingDocuments) {}
