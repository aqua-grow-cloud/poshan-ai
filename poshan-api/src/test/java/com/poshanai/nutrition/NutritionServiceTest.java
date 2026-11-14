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

    private static Per100g macros(String protein, String carbs, String fat, String fibre) {
        return new Per100g(d(protein), d(carbs), d(fat), d(fibre));
    }

    @Test
    void addsUpGramsTimesPer100gAndDividesByServings() {
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("160", false, macros("7", "78", "0.6", "1.2")),
                        amount("15", false, macros("0", "0", "100", "0"))),
                2);

        assertThat(result.total().proteinG()).isEqualByComparingTo("11.2");
        assertThat(result.total().carbsG()).isEqualByComparingTo("124.8");
        assertThat(result.total().fatG()).isEqualByComparingTo("16.0");
        assertThat(result.total().fibreG()).isEqualByComparingTo("1.9");
        assertThat(result.perServing().proteinG()).isEqualByComparingTo("5.6");
        assertThat(result.perServing().fatG()).isEqualByComparingTo("8.0");
        assertThat(result.missing()).isEmpty();
        assertThat(result.approximate()).isFalse();
    }

    @Test
    void caloriesAreFourPerGramOfProteinAndCarbsAndNinePerGramOfFat() {
        // 10 g protein, 20 g carbohydrate, 5 g fat in 100 g: 40 + 80 + 45 = 165 kcal.
        NutritionResult result =
                nutritionService.compute(List.of(amount("100", false, macros("10", "20", "5", "0"))), 1);

        assertThat(result.total().kcal()).isEqualByComparingTo("165.0");
        assertThat(result.perServing().kcal()).isEqualByComparingTo("165.0");
    }

    @Test
    void fibreDoesNotChangeTheCalories() {
        NutritionResult noFibre =
                nutritionService.compute(List.of(amount("100", false, macros("10", "20", "5", "0"))), 1);
        NutritionResult muchFibre =
                nutritionService.compute(List.of(amount("100", false, macros("10", "20", "5", "15"))), 1);

        assertThat(muchFibre.total().kcal())
                .isEqualByComparingTo(noFibre.total().kcal());
        assertThat(muchFibre.total().fibreG()).isEqualByComparingTo("15.0");
    }

    @Test
    void caloriesAreRoundedOnceAtTheEnd() {
        // 160 g of (7, 78, 0.6) plus 15 g fat: 44.8 + 499.2 + 143.64 = 687.64 kcal; 343.82 per serving.
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("160", false, macros("7", "78", "0.6", "1.2")),
                        amount("15", false, macros("0", "0", "100", "0"))),
                2);

        assertThat(result.total().kcal()).isEqualByComparingTo("687.6");
        assertThat(result.perServing().kcal()).isEqualByComparingTo("343.8");
    }

    @Test
    void aMissingFibreValueLeavesCaloriesAvailable() {
        Per100g noFibre = new Per100g(d("0"), d("0"), d("100"), null);

        NutritionResult result = nutritionService.compute(
                List.of(amount("100", false, macros("7", "78", "0.6", "1.2")), amount("10", false, noFibre)), 1);

        assertThat(result.total().fibreG()).isNull();
        assertThat(result.missing()).containsExactly(Nutrient.FIBRE);
        assertThat(result.total().kcal()).isNotNull();
    }

    @Test
    void aMissingMacroMakesCaloriesMissingToo() {
        Per100g noFat = new Per100g(d("10"), d("20"), null, d("1"));

        NutritionResult result = nutritionService.compute(List.of(amount("100", false, noFat)), 1);

        assertThat(result.total().fatG()).isNull();
        assertThat(result.total().kcal()).isNull();
        assertThat(result.perServing().kcal()).isNull();
        assertThat(result.missing()).containsExactlyInAnyOrder(Nutrient.KCAL, Nutrient.FAT);
        assertThat(result.total().proteinG()).isEqualByComparingTo("10.0");
    }

    @Test
    void anIngredientWithNoCompositionAtAllMakesEveryNutrientMissing() {
        NutritionResult result = nutritionService.compute(
                List.of(amount("100", false, macros("7", "78", "0.6", "1.2")), amount("5", true, null)), 2);

        assertThat(result.total()).isEqualTo(new Nutrients(null, null, null, null, null));
        assertThat(result.perServing()).isEqualTo(new Nutrients(null, null, null, null, null));
        assertThat(result.missing()).containsExactlyInAnyOrder(Nutrient.values());
    }

    @Test
    void aRealZeroIsNotMissing() {
        NutritionResult result = nutritionService.compute(List.of(amount("5", false, macros("0", "0", "0", "0"))), 1);

        assertThat(result.total().kcal()).isEqualByComparingTo("0");
        assertThat(result.missing()).isEmpty();
    }

    @Test
    void anEstimatedAmountMakesTheWholeResultApproximate() {
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("100", false, macros("7", "78", "0.6", "1.2")),
                        amount("5", true, macros("1", "1", "1", "1"))),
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
                nutritionService.compute(List.of(amount("100", false, macros("100", "0", "0", "0"))), 3);

        assertThat(result.perServing().kcal()).isEqualByComparingTo("133.3");
        assertThat(result.total().kcal()).isEqualByComparingTo("400.0");
    }

    @Test
    void decimalsAddUpExactly() {
        NutritionResult result = nutritionService.compute(
                List.of(
                        amount("100", false, macros("0.1", "0", "0", "0")),
                        amount("100", false, macros("0.2", "0", "0", "0"))),
                1);

        assertThat(result.total().proteinG()).isEqualByComparingTo("0.3");
        assertThat(result.total().kcal()).isEqualByComparingTo("1.2");
    }

    @Test
    void aRecipeNeedsAtLeastOneServing() {
        assertThatThrownBy(() -> nutritionService.compute(List.of(), 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
