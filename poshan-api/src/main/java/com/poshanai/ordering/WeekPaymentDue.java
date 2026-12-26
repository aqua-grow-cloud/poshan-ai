package com.poshanai.ordering;

import java.time.LocalDate;
import java.util.UUID;

/** A week will be charged by itself, in a country where the customer has to be told before. */
public record WeekPaymentDue(
        UUID eventId,
        UUID serviceWeekId,
        UUID userId,
        String market,
        String contractNo,
        LocalDate week,
        int amountCents) {}
