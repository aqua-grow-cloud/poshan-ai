package com.poshanai.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** One line of a bill. The amount includes the tax. */
@Embeddable
public record MoneyLine(
        @Column(nullable = false) String description,
        @Column(name = "amount_cents", nullable = false) int amountCents,
        @Column(name = "tax_percent", nullable = false) BigDecimal taxPercent) {}
