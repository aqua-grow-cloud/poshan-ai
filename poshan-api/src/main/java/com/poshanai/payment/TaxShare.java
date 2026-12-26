package com.poshanai.payment;

import java.math.BigDecimal;

/** One of the taxes that together make up the tax on a sale. */
public record TaxShare(String name, BigDecimal percent, int cents) {}
