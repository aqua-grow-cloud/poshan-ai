package com.poshanai.ordering;

import java.time.LocalDate;
import java.util.UUID;

/** @param givenUp the week is cancelled; otherwise the payment is tried again, or the customer has to confirm it */
public record WeekPaymentFailed(UUID eventId, UUID userId, LocalDate week, boolean givenUp) {}
