package com.poshanai.ordering;

import java.util.List;
import java.util.UUID;

/** Another kitchen cooks than the one the customer was shown. */
public record KitchenChanged(UUID eventId, UUID userId, List<String> meals) {}
