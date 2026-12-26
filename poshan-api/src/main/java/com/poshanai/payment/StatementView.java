package com.poshanai.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * @param organisation the name of the partner
 * @param payable false when the partner has no approved bank details, so nothing can be paid
 */
public record StatementView(
        UUID id,
        UUID organisationId,
        String organisation,
        String market,
        LocalDate month,
        StatementStatus status,
        int totalCents,
        List<StatementLine> lines,
        boolean payable,
        @Schema(nullable = true) LocalDate paidOn,
        @Schema(nullable = true) String bankReference) {}
