package com.poshanai.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record OpenPaymentView(UUID serviceWeekId, LocalDate week, int amountCents, Instant retriesEndAt) {}
