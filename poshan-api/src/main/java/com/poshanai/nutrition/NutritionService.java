package com.poshanai.nutrition;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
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
    /** What is measured per ingredient; energy is worked out from the first three. */
    private static final List<Nutrient> MEASURED =
            List.of(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.FIBRE);
    /** kcal per gram of protein, carbohydrate and fat. Fibre is not counted separately. */
    private static final BigDecimal KCAL_PER_G_PROTEIN = BigDecimal.valueOf(4);

    private static final BigDecimal KCAL_PER_G_CARBS = BigDecimal.valueOf(4);
    private static final BigDecimal KCAL_PER_G_FAT = BigDecimal.valueOf(9);
    private static final int REPORTED_DECIMALS = 1;

    public NutritionResult compute(List<IngredientAmount> amounts, int servings) {
        if (servings < 1) {
            throw new IllegalArgumentException("A recipe has at least one serving.");
        }
        Map<Nutrient, BigDecimal> totals = new EnumMap<>(Nutrient.class);
        for (Nutrient nutrient : MEASURED) {
            BigDecimal total = totalOf(nutrient, amounts);
            if (total != null) {
                totals.put(nutrient, total);
            }
        }
        BigDecimal energy = energyFrom(totals);
        if (energy != null) {
            totals.put(Nutrient.KCAL, energy);
        }
        List<Nutrient> missing = Arrays.stream(Nutrient.values())
                .filter(nutrient -> !totals.containsKey(nutrient))
                .toList();
        boolean approximate = amounts.stream().anyMatch(IngredientAmount::estimated);
        return new NutritionResult(nutrients(totals, 1), nutrients(totals, servings), missing, approximate);
    }

    /**
     * Calories are calculated from the macros for every recipe: 4 per gram of protein and carbohydrate, 9 per gram
     * of fat. Missing as soon as one macro is missing.
     */
    private static BigDecimal energyFrom(Map<Nutrient, BigDecimal> totals) {
        BigDecimal protein = totals.get(Nutrient.PROTEIN);
        BigDecimal carbs = totals.get(Nutrient.CARBS);
        BigDecimal fat = totals.get(Nutrient.FAT);
        if (protein == null || carbs == null || fat == null) {
            return null;
        }
        return protein.multiply(KCAL_PER_G_PROTEIN)
                .add(carbs.multiply(KCAL_PER_G_CARBS))
                .add(fat.multiply(KCAL_PER_G_FAT));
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
