package com.poshanai.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Amounts of a credit note are negative.
 *
 * @param place the state it was delivered to, with its number in tax papers; null where addresses have none
 * @param serviceCode the official code of what was sold; null where none is asked for
 * @param note a sentence the law wants to see; null for none
 * @param corrects the invoice a credit note belongs to; null on an invoice
 */
public record InvoiceView(
        UUID id,
        String number,
        String market,
        InvoiceKind kind,
        Instant issuedAt,
        String seller,
        String recipient,
        @Schema(nullable = true) String place,
        @Schema(nullable = true) String serviceCode,
        @Schema(nullable = true) String note,
        @Schema(nullable = true) Reference corrects,
        List<MoneyLine> lines,
        List<TaxPart> taxes,
        int totalCents) {

    public record Reference(String number, Instant issuedAt) {}
}
