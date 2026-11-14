package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class RecipeBrowseIT extends CatalogueIntegrationTest {

    private static final String RECIPES = "/api/v1/recipes";

    @BeforeEach
    void loadSample() throws Exception {
        importSample();
    }

    @Test
    void nothingIsVisibleUntilItIsPublished() throws Exception {
        UUID jeera = recipeId("jeera-rice");
        assertThat(json(get(RECIPES, "alice")).size()).isZero();
        assertThat(get(RECIPES + "/" + jeera, "alice").statusCode()).isEqualTo(404);

        UUID alooChana = recipeId("aloo-chana");
        setStatus("recipes", alooChana, "REVIEWED");
        assertThat(get(RECIPES + "/" + alooChana, "alice").statusCode()).isEqualTo(404);

        publishAllIngredientsAndRecipe("jeera-rice");
        // Even the operator sees drafts only through the operator endpoints.
        publishedThenSentBack("sambar");
        assertThat(get(RECIPES + "/" + recipeId("sambar"), "operator").statusCode())
                .isEqualTo(404);
        assertThat(json(get(RECIPES, "alice")).size()).isEqualTo(1);
        assertThat(get(RECIPES + "/" + jeera, "alice").statusCode()).isEqualTo(200);
    }

    @Test
    void anySignedInUserMayBrowseAndAnonymousMayNot() throws Exception {
        publishAllIngredientsAndRecipe("jeera-rice");

        assertThat(get(RECIPES, "alice").statusCode()).isEqualTo(200);
        assertThat(get(RECIPES, "operator").statusCode()).isEqualTo(200);
        assertThat(get(RECIPES).statusCode()).isEqualTo(401);
        assertThat(get(RECIPES + "/" + recipeId("jeera-rice")).statusCode()).isEqualTo(401);
    }

    @Test
    void aPublishedRecipeShowsComputedNutritionPerServingAndInTotal() throws Exception {
        publishAllIngredientsAndRecipe("jeera-rice");

        JsonNode recipe = json(get(RECIPES + "/" + recipeId("jeera-rice"), "alice"));
        JsonNode nutrition = recipe.get("nutrition");

        // Calories come from the macros, not from the sourced kcal value (rice says 350 per 100 g in the file, its
        // macros give 345.4): 160 g rice (7 g protein, 78 g carbs, 0.6 g fat) + 15 g ghee (100 g fat per 100 g):
        // 44.8 + 499.2 + 143.64 = 687.64 kcal for 2 servings.
        assertThat(nutrition.get("total").get("kcal").decimalValue()).isEqualByComparingTo("687.6");
        assertThat(nutrition.get("perServing").get("kcal").decimalValue()).isEqualByComparingTo("343.8");
        assertThat(nutrition.get("perServing").get("proteinG").decimalValue()).isEqualByComparingTo("5.6");
        // Ghee has no fibre value: fibre is missing, not zero.
        assertThat(nutrition.get("perServing").get("fibreG").isNull()).isTrue();
        assertThat(nutrition.get("missing").toString()).contains("FIBRE").doesNotContain("KCAL");
        assertThat(nutrition.get("approximate").asBoolean()).isFalse();
        assertThat(recipe.get("ingredients").size()).isEqualTo(3);
        assertThat(recipe.get("allergens").toString()).contains("MILK");
        assertThat(recipe.get("dietTags").toString()).contains("VEGETARIAN").doesNotContain("VEGAN");
    }

    @Test
    void anIngredientWithoutCompositionMakesTheEnergyUnavailableNeverAGuess() throws Exception {
        publishAllIngredientsAndRecipe("sambar");

        JsonNode recipe = json(get(RECIPES + "/" + recipeId("sambar"), "alice"));

        // Curry leaves have no composition record in the sample file.
        assertThat(recipe.get("nutrition").get("perServing").get("kcal").isNull())
                .isTrue();
        assertThat(recipe.get("nutrition").get("missing").size()).isEqualTo(5);
        // An estimated amount (a few curry leaves) makes the result approximate.
        assertThat(recipe.get("nutrition").get("approximate").asBoolean()).isTrue();
        JsonNode card = json(get(RECIPES, "alice")).get(0);
        assertThat(card.get("kcalPerServing").isNull()).isTrue();
        assertThat(card.get("approximate").asBoolean()).isTrue();
    }

    @Test
    void theListCanBeNarrowedByTextCuisineDietAndTime() throws Exception {
        for (String key : new String[] {"sambar", "jeera-rice", "palak-paneer", "aloo-chana", "chicken-curry"}) {
            publishAllIngredientsAndRecipe(key);
        }

        assertThat(names(RECIPES))
                .containsExactlyInAnyOrder("Aloo chana", "Chicken curry", "Jeera rice", "Palak paneer", "Sambar");
        assertThat(names(RECIPES + "?q=RICE")).containsExactly("Jeera rice");
        assertThat(names(RECIPES + "?cuisine=south%20indian")).containsExactly("Sambar");
        assertThat(names(RECIPES + "?diet=VEGAN")).containsExactlyInAnyOrder("Sambar", "Aloo chana");
        assertThat(names(RECIPES + "?diet=VEGETARIAN"))
                .containsExactlyInAnyOrder("Sambar", "Aloo chana", "Jeera rice", "Palak paneer");
        assertThat(names(RECIPES + "?maxMinutes=30")).containsExactly("Jeera rice");
        assertThat(names(RECIPES + "?diet=VEGAN&maxMinutes=40")).containsExactly("Aloo chana");
        assertThat(names(RECIPES + "?q=zzz")).isEmpty();
    }

    @Test
    void percentAndUnderscoreInTheSearchTextAreTakenLiterally() throws Exception {
        publishAllIngredientsAndRecipe("jeera-rice");

        assertThat(names(RECIPES + "?q=%25")).isEmpty();
        assertThat(names(RECIPES + "?q=_")).isEmpty();
        assertThat(get(RECIPES + "?diet=NOT_A_DIET", "alice").statusCode()).isEqualTo(400);
    }

    @Test
    void aRecipeSentBackToDraftDisappearsFromBrowsing() throws Exception {
        publishAllIngredientsAndRecipe("jeera-rice");
        assertThat(names(RECIPES)).hasSize(1);

        setStatus("recipes", recipeId("jeera-rice"), "DRAFT");

        assertThat(names(RECIPES)).isEmpty();
        assertThat(get(RECIPES + "/" + recipeId("jeera-rice"), "alice").statusCode())
                .isEqualTo(404);
    }

    @Test
    void theOperatorDetailAlsoShowsNutritionOfADraft() throws Exception {
        JsonNode detail = json(get(OPERATOR_RECIPES + "/" + recipeId("jeera-rice"), "operator"));

        assertThat(detail.get("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.get("nutrition").get("perServing").get("kcal").decimalValue())
                .isEqualByComparingTo("343.8");
    }

    private void publishedThenSentBack(String key) throws Exception {
        publishAllIngredientsAndRecipe(key);
        setStatus("recipes", recipeId(key), "DRAFT");
    }

    private java.util.List<String> names(String path) throws Exception {
        java.util.List<String> names = new java.util.ArrayList<>();
        json(get(path, "alice")).forEach(card -> names.add(card.get("name").asText()));
        return names;
    }
}
