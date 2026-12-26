package com.poshanai.payment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Amounts of a credit note are negative. */
public record InvoiceView(
        UUID id,
        String number,
        String market,
        InvoiceKind kind,
        Instant issuedAt,
        String seller,
        String recipient,
        List<MoneyLine> lines,
        List<TaxPart> taxes,
        int totalCents) {}
