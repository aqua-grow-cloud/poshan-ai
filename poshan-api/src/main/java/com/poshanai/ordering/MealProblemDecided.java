package com.poshanai.ordering;

import java.util.UUID;

public record MealProblemDecided(
        UUID eventId, UUID userId, String market, String meal, int refundCents, String answer) {}
