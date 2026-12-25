package com.poshanai.fulfilment;

import java.time.LocalDate;
import java.util.UUID;

/** An operator allowed another ingredient in meals that customers have ordered. */
public record IngredientReplaced(
        UUID eventId, UUID userId, String meal, LocalDate serviceDate, String replaced, String substitute) {}
