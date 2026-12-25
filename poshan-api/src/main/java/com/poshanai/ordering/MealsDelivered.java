package com.poshanai.ordering;

import java.util.List;
import java.util.UUID;

public record MealsDelivered(UUID eventId, UUID userId, List<String> meals) {}
