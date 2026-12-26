package com.poshanai.ordering;

import java.time.Instant;
import java.util.UUID;

public record MealsOnTheWay(UUID eventId, UUID userId, String market, String driver, Instant expectedAt) {}
