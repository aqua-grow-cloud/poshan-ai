package com.poshanai.ordering;

import java.time.LocalDate;
import java.util.UUID;

public record WeekPaid(UUID eventId, UUID userId, String market, LocalDate week, int amountCents) {}
