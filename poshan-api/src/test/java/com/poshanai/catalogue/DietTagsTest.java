package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.catalogue.internal.DietTags;
import java.util.List;
import org.junit.jupiter.api.Test;

class DietTagsTest {

    @Test
    void allVeganIngredientsMakeAVeganAndVegetarianRecipe() {
        assertThat(DietTags.deriveFrom(List.of(DietClass.VEGAN, DietClass.VEGAN)))
                .containsExactlyInAnyOrder(DietTag.VEGAN, DietTag.VEGETARIAN);
    }

    @Test
    void oneVegetarianIngredientMakesTheRecipeVegetarianOnly() {
        assertThat(DietTags.deriveFrom(List.of(DietClass.VEGAN, DietClass.VEGETARIAN)))
                .containsExactly(DietTag.VEGETARIAN);
    }

    @Test
    void oneAnimalIngredientMeansNoTag() {
        assertThat(DietTags.deriveFrom(List.of(DietClass.VEGAN, DietClass.VEGETARIAN, DietClass.ANIMAL)))
                .isEmpty();
    }

    @Test
    void aRecipeWithNoIngredientsClaimsNothing() {
        assertThat(DietTags.deriveFrom(List.of())).isEmpty();
    }
}
