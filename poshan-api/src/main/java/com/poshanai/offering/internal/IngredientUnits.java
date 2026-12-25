package com.poshanai.offering.internal;

import com.poshanai.offering.QuantityUnit;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** What household measures weigh. Plain SQL: a small lookup table without an identity of its own. */
@Component
@RequiredArgsConstructor
public class IngredientUnits {

    private final JdbcTemplate jdbcTemplate;

    public void set(UUID ingredientId, QuantityUnit unit, BigDecimal grams) {
        jdbcTemplate.update(
                "INSERT INTO offering.ingredient_unit (ingredient_id, unit, grams) VALUES (?, ?, ?)"
                        + " ON CONFLICT (ingredient_id, unit) DO UPDATE SET grams = EXCLUDED.grams",
                ingredientId,
                unit.name(),
                grams);
    }

    /** Grams per unit; empty when nobody has entered it. */
    public Optional<BigDecimal> grams(UUID ingredientId, QuantityUnit unit) {
        if (unit == QuantityUnit.GRAM) {
            return Optional.of(BigDecimal.ONE);
        }
        return jdbcTemplate
                .queryForList(
                        "SELECT grams FROM offering.ingredient_unit WHERE ingredient_id = ? AND unit = ?",
                        BigDecimal.class,
                        ingredientId,
                        unit.name())
                .stream()
                .findFirst();
    }
}
