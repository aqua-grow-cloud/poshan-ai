package com.poshanai.payment;

/** All equal pieces of work of a month together, for example 40 portions at 4.00 euros. */
public record StatementLine(EarningKind kind, String description, int quantity, int unitCents, int totalCents) {}
