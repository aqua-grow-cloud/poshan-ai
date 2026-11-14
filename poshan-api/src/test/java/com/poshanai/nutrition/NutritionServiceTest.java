package com.poshanai.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class NutritionServiceTest {

    private final NutritionService nutritionService = new NutritionService();

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    private static IngredientAmount amount(String grams, boolean estimated, Per100g per100g) {
        return new IngredientAmount(d(grams), estimated, per100g);
    }

    private static Per100g full(String kcal, String protein, String carbs, String fat, String fibre) {
        return new Per100g(d(kcal), d(protein), d(carbs), d(fat), d(fibre));
    }

    @Test
    void addsUpGramsTimesPer100gAndDividesByServings() {
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("160", false, full("350", "7", "78", "0.6", "1.2")),
                        amount("15", false, full("900", "0", "0", "100", "0"))),
                2);

        assertThat(result.total().kcal()).isEqualByComparingTo("695.0");
        assertThat(result.perServing().kcal()).isEqualByComparingTo("347.5");
        assertThat(result.total().proteinG()).isEqualByComparingTo("11.2");
        assertThat(result.perServing().fatG()).isEqualByComparingTo("8.0");
        assertThat(result.missing()).isEmpty();
        assertThat(result.approximate()).isFalse();
    }

    @Test
    void aMissingValueMakesThatNutrientMissingAndOthersStillCount() {
        Per100g noFibre = new Per100g(d("900"), d("0"), d("0"), d("100"), null);

        NutritionResult result = nutritionService.compute(
                List.of(amount("100", false, full("350", "7", "78", "0.6", "1.2")), amount("10", false, noFibre)), 1);

        assertThat(result.total().fibreG()).isNull();
        assertThat(result.perServing().fibreG()).isNull();
        assertThat(result.missing()).containsExactly(Nutrient.FIBRE);
        assertThat(result.total().kcal()).isEqualByComparingTo("440.0");
    }

    @Test
    void anIngredientWithNoCompositionAtAllMakesEveryNutrientMissing() {
        NutritionResult result = nutritionService.compute(
                List.of(amount("100", false, full("350", "7", "78", "0.6", "1.2")), amount("5", true, null)), 2);

        assertThat(result.total()).isEqualTo(new Nutrients(null, null, null, null, null));
        assertThat(result.perServing()).isEqualTo(new Nutrients(null, null, null, null, null));
        assertThat(result.missing()).containsExactlyInAnyOrder(Nutrient.values());
    }

    @Test
    void aRealZeroIsNotMissing() {
        NutritionResult result =
                nutritionService.compute(List.of(amount("5", false, full("0", "0", "0", "0", "0"))), 1);

        assertThat(result.total().kcal()).isEqualByComparingTo("0");
        assertThat(result.missing()).isEmpty();
    }

    @Test
    void anEstimatedAmountMakesTheWholeResultApproximate() {
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("100", false, full("350", "7", "78", "0.6", "1.2")),
                        amount("5", true, full("10", "1", "1", "1", "1"))),
                1);

        assertThat(result.approximate()).isTrue();
        assertThat(result.total().kcal()).isNotNull();
    }

    @Test
    void aRecipeWithNoIngredientsHasNothingToReport() {
        NutritionResult result = nutritionService.compute(List.of(), 4);

        assertThat(result.total().kcal()).isNull();
        assertThat(result.missing()).containsExactlyInAnyOrder(Nutrient.values());
        assertThat(result.approximate()).isFalse();
    }

    @Test
    void roundsOnceAtTheEndSoThirdsDoNotDrift() {
        NutritionResult result =
                nutritionService.compute(List.of(amount("100", false, full("100", "0", "0", "0", "0"))), 3);

        assertThat(result.perServing().kcal()).isEqualByComparingTo("33.3");
        assertThat(result.total().kcal()).isEqualByComparingTo("100.0");
    }

    @Test
    void decimalsAddUpExactly() {
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("100", false, full("0.1", "0", "0", "0", "0")),
                        amount("100", false, full("0.2", "0", "0", "0", "0"))),
                1);

        assertThat(result.total().kcal()).isEqualByComparingTo("0.3");
    }

    @Test
    void aRecipeNeedsAtLeastOneServing() {
        assertThatThrownBy(() -> nutritionService.compute(List.of(), 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
