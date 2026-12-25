package com.poshanai.offering.internal;

import com.poshanai.nutrition.Nutrient;
import com.poshanai.nutrition.Nutrients;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Adds up meals. A value missing in one of them is missing in the total: it is never counted as zero. */
public final class NutrientTotals {

    private NutrientTotals() {}

    public static Nutrients sum(Collection<Nutrients> parts) {
        return new Nutrients(
                add(parts, Nutrients::kcal),
                add(parts, Nutrients::proteinG),
                add(parts, Nutrients::carbsG),
                add(parts, Nutrients::fatG),
                add(parts, Nutrients::fibreG));
    }

    public static List<Nutrient> missing(Nutrients total) {
        List<Nutrient> missing = new ArrayList<>();
        Map<Nutrient, BigDecimal> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.KCAL, total.kcal());
        values.put(Nutrient.PROTEIN, total.proteinG());
        values.put(Nutrient.CARBS, total.carbsG());
        values.put(Nutrient.FAT, total.fatG());
        values.put(Nutrient.FIBRE, total.fibreG());
        values.forEach((nutrient, value) -> {
            if (value == null) {
                missing.add(nutrient);
            }
        });
        return missing;
    }

    private static BigDecimal add(Collection<Nutrients> parts, Function<Nutrients, BigDecimal> value) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Nutrients part : parts) {
            BigDecimal amount = part == null ? null : value.apply(part);
            if (amount == null) {
                return null;
            }
            sum = sum.add(amount);
        }
        return parts.isEmpty() ? null : sum;
    }
}
