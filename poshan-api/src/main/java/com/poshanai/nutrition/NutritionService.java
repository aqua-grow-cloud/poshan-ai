package com.poshanai.nutrition;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Computes nutrition from ingredient amounts. The one rule that matters: a nutrient is only reported when
 * every ingredient has a value for it. A missing value makes that nutrient missing for the whole recipe;
 * it is never counted as zero, because a total that silently leaves something out would be a made-up number.
 */
@Service
public class NutritionService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int REPORTED_DECIMALS = 1;

    public NutritionResult compute(List<IngredientAmount> amounts, int servings) {
        if (servings < 1) {
            throw new IllegalArgumentException("A recipe has at least one serving.");
        }
        Map<Nutrient, BigDecimal> totals = new EnumMap<>(Nutrient.class);
        List<Nutrient> missing = new ArrayList<>();
        for (Nutrient nutrient : Nutrient.values()) {
            BigDecimal total = totalOf(nutrient, amounts);
            if (total == null) {
                missing.add(nutrient);
            } else {
                totals.put(nutrient, total);
            }
        }
        boolean approximate = amounts.stream().anyMatch(IngredientAmount::estimated);
        return new NutritionResult(
                nutrients(totals, 1), nutrients(totals, servings), List.copyOf(missing), approximate);
    }

    /** The exact sum, or null when there is nothing to add up or any ingredient lacks the value. */
    private static BigDecimal totalOf(Nutrient nutrient, List<IngredientAmount> amounts) {
        if (amounts.isEmpty()) {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (IngredientAmount amount : amounts) {
            BigDecimal per100g =
                    amount.per100g() == null ? null : amount.per100g().valueOf(nutrient);
            if (per100g == null) {
                return null;
            }
            sum = sum.add(per100g.multiply(amount.quantityG()).divide(HUNDRED, MathContext.DECIMAL128));
        }
        return sum;
    }

    private static Nutrients nutrients(Map<Nutrient, BigDecimal> totals, int divisor) {
        return new Nutrients(
                reported(totals.get(Nutrient.KCAL), divisor),
                reported(totals.get(Nutrient.PROTEIN), divisor),
                reported(totals.get(Nutrient.CARBS), divisor),
                reported(totals.get(Nutrient.FAT), divisor),
                reported(totals.get(Nutrient.FIBRE), divisor));
    }

    /** Rounds once, at the end, so rounding errors cannot add up. */
    private static BigDecimal reported(BigDecimal exact, int divisor) {
        if (exact == null) {
            return null;
        }
        return exact.divide(BigDecimal.valueOf(divisor), MathContext.DECIMAL128)
                .setScale(REPORTED_DECIMALS, RoundingMode.HALF_UP);
    }
}
