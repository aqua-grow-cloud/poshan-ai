package com.poshanai.ordering;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What became of the paid meals of one day in one kitchen. Every meal counts once: {@code confirmed} is the sum of all
 * the others.
 *
 * @param kitchenId null for meals that no kitchen cooks
 * @param waiting no kitchen has said yes so far
 * @param accepted a kitchen has said yes, or is cooking
 * @param cancelled stopped before it was cooked or for safety; like a failed meal it was promised and did not arrive
 */
public record MealFigures(
        LocalDate day,
        @Schema(nullable = true) UUID kitchenId,
        @Schema(nullable = true) String kitchen,
        long confirmed,
        long waiting,
        long accepted,
        long packed,
        long onTheWay,
        long delivered,
        long failed,
        long cancelled) {}
