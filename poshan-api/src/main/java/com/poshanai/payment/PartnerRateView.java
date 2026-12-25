package com.poshanai.payment;

import java.time.LocalDate;

public record PartnerRateView(RateKind kind, int amountCents, LocalDate validFrom) {}
