package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

@ExtendWith(OutputCaptureExtension.class)
class CatalogueImportIT extends CatalogueIntegrationTest {

    @Test
    void theOperatorImportsTheSampleFileAsDraftsAndNothingAboutValuesIsLogged(CapturedOutput output) throws Exception {
        HttpResponse<String> response = importAsOperator(sampleFile());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode report = json(response);
        assertThat(report.get("applied").asBoolean()).isTrue();
        assertThat(report.get("ingredientsCreated").asInt()).isEqualTo(15);
        assertThat(report.get("recipesCreated").asInt()).isEqualTo(5);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient WHERE status = 'DRAFT'"))
                .isEqualTo(15);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE status = 'DRAFT'"))
                .isEqualTo(5);
        assertThat(count("SELECT count(*) FROM catalogue.recipe_ingredient")).isEqualTo(8 + 3 + 6 + 6 + 5);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient_allergen")).isEqualTo(3);
        // The estimated flag is kept, and a missing value stays missing rather than becoming zero.
        assertThat(count("SELECT count(*) FROM catalogue.recipe_ingredient WHERE quantity_estimated"))
                .isEqualTo(2);
        assertThat(count("""
                        SELECT count(*) FROM catalogue.ingredient_composition c
                        JOIN catalogue.ingredient i ON i.id = c.ingredient_id
                        WHERE i.import_key = 'ghee' AND c.fibre_g IS NULL AND c.fat_g = 100
                        """)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM catalogue.composition_source WHERE name = 'TEST-ONLY'"))
                .isEqualTo(1);
        // Counts are logged, composition values are not.
        assertThat(output.getAll()).contains("Catalogue imported").doesNotContain("123.45");
    }

    @Test
    void importingTheSameFileAgainRewritesDraftsAndDuplicatesNothing() throws Exception {
        importSample();

        ObjectNode changed = sampleFile();
        ((ObjectNode) array(changed, "recipes").get(0)).put("name", "Sambar (renamed)");
        HttpResponse<String> second = importAsOperator(changed);

        assertThat(second.statusCode()).isEqualTo(200);
        JsonNode report = json(second);
        assertThat(report.get("ingredientsCreated").asInt()).isZero();
        assertThat(report.get("ingredientsUpdated").asInt()).isEqualTo(15);
        assertThat(report.get("recipesCreated").asInt()).isZero();
        assertThat(report.get("recipesUpdated").asInt()).isEqualTo(5);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient")).isEqualTo(15);
        assertThat(count("SELECT count(*) FROM catalogue.recipe_ingredient")).isEqualTo(28);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient_composition"))
                .isEqualTo(14);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE name = 'Sambar (renamed)'"))
                .isEqualTo(1);
    }

    @Test
    void anImportWritesOneAuditEventWithCountsOnly() throws Exception {
        int before = count("SELECT count(*) FROM audit.audit_event WHERE action = 'CATALOGUE_IMPORTED'");

        importSample();

        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'CATALOGUE_IMPORTED'"))
                .isEqualTo(before + 1);
        String metadata = jdbcTemplate.queryForObject(
                "SELECT metadata::text FROM audit.audit_event WHERE action = 'CATALOGUE_IMPORTED'"
                        + " ORDER BY occurred_at DESC LIMIT 1",
                String.class);
        assertThat(metadata).contains("recipesCreated").doesNotContain("123.45").doesNotContain("Sambar");
    }

    @Test
    void aFileWithAnyProblemIsRefusedWholeAndEveryProblemIsListed() throws Exception {
        ObjectNode file = sampleFile();
        // 1: a recipe line names an ingredient nobody defines. 2: a repeated recipe key.
        ((ObjectNode) array((ObjectNode) array(file, "recipes").get(0), "ingredients")
                        .get(0))
                .put("ingredientKey", "no-such-ingredient");
        array(file, "recipes").add(array(file, "recipes").get(1).deepCopy());

        HttpResponse<String> response = importAsOperator(file);

        assertThat(response.statusCode()).isEqualTo(422);
        JsonNode report = json(response);
        assertThat(report.get("applied").asBoolean()).isFalse();
        assertThat(report.get("problems").toString())
                .contains("no-such-ingredient")
                .contains("Recipe key 'jeera-rice' appears twice");
        assertThat(count("SELECT count(*) FROM catalogue.ingredient")).isZero();
        assertThat(count("SELECT count(*) FROM catalogue.recipe")).isZero();
    }

    @Test
    void aCompositionCitingAnUndeclaredSourceIsRefused() throws Exception {
        ObjectNode file = sampleFile();
        ((ObjectNode) array(file, "ingredients").get(0).get("composition")).put("sourceName", "Somewhere else");

        HttpResponse<String> response = importAsOperator(file);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).contains("does not list under sources");
    }

    @Test
    void aReviewedOrPublishedItemIsNeverChangedByAnImport() throws Exception {
        importSample();
        publishAllIngredientsAndRecipe("jeera-rice");

        ObjectNode changed = sampleFile();
        ((ObjectNode) array(changed, "recipes").get(1)).put("name", "Jeera rice, changed");
        ((ObjectNode) array(changed, "ingredients").get(1)).put("name", "Basmati, changed");
        HttpResponse<String> response = importAsOperator(changed);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(json(response).get("problems").toString())
                .contains("Recipe 'jeera-rice' is PUBLISHED")
                .contains("Ingredient 'basmati-rice' is PUBLISHED");
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE name = 'Jeera rice'"))
                .isEqualTo(1);
        // Even the drafts of the same file stayed untouched: all or nothing.
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE name = 'Sambar (renamed)'"))
                .isZero();

        // Unchanged published items are not a problem: the same sample file goes in again without them.
        HttpResponse<String> again = importAsOperator(sampleFile());
        assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE status = 'PUBLISHED'"))
                .isEqualTo(1);

        // After sending the changed items back to draft, the changed file goes in.
        assertThat(setStatus("recipes", recipeId("jeera-rice"), "DRAFT").statusCode())
                .isEqualTo(200);
        assertThat(setStatus("ingredients", ingredientId("basmati-rice"), "DRAFT")
                        .statusCode())
                .isEqualTo(200);
        assertThat(importAsOperator(changed).statusCode()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE name = 'Jeera rice, changed'"))
                .isEqualTo(1);
    }

    @Test
    void aRecipeMayUseAnIngredientAlreadyInTheCatalogue() throws Exception {
        importSample();
        ObjectNode second = jsonMapper.createObjectNode();
        second.put("formatVersion", 1);
        ObjectNode recipe = jsonMapper.createObjectNode();
        recipe.put("key", "plain-rice");
        recipe.put("name", "Plain rice");
        recipe.put("cuisine", "North Indian");
        recipe.put("prepMinutes", 1);
        recipe.put("cookMinutes", 15);
        recipe.put("difficulty", "EASY");
        recipe.put("servings", 2);
        recipe.putArray("ingredients")
                .addObject()
                .put("ingredientKey", "basmati-rice")
                .put("quantityG", 150)
                .put("estimated", false);
        recipe.putArray("steps").add("Cook the rice.");
        second.putArray("recipes").add(recipe);

        HttpResponse<String> response = importAsOperator(second);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM catalogue.recipe")).isEqualTo(6);
    }

    @Test
    void aBadlyShapedFileIsRejectedBeforeAnythingIsLookedAt() throws Exception {
        ObjectNode wrongVersion = sampleFile();
        wrongVersion.put("formatVersion", 2);
        ObjectNode zeroGrams = sampleFile();
        ((ObjectNode) array((ObjectNode) array(zeroGrams, "recipes").get(0), "ingredients")
                        .get(0))
                .put("quantityG", 0);
        ObjectNode badKey = sampleFile();
        ((ObjectNode) array(badKey, "ingredients").get(0)).put("key", "Has Spaces");
        ObjectNode unknownDietClass = sampleFile();
        ((ObjectNode) array(unknownDietClass, "ingredients").get(0)).put("dietClass", "PESCATARIAN");

        for (ObjectNode file : new ObjectNode[] {wrongVersion, zeroGrams, badKey, unknownDietClass}) {
            assertThat(importAsOperator(file).statusCode()).isEqualTo(400);
        }
        assertThat(count("SELECT count(*) FROM catalogue.ingredient")).isZero();
    }

    @Test
    void onlyTheOperatorMayImport() throws Exception {
        HttpResponse<String> asFamilyMember =
                call("POST", IMPORT, "alice", jsonMapper.writeValueAsString(sampleFile()));
        HttpResponse<String> withoutToken = get(OPERATOR_RECIPES);

        assertThat(asFamilyMember.statusCode()).isEqualTo(403);
        assertThat(withoutToken.statusCode()).isEqualTo(401);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient")).isZero();
    }

    private ObjectNode fileWithRecipe(String key, String kind, String stepsJson) throws Exception {
        ObjectNode file = sampleFile();
        array(file, "recipes").removeAll();
        array(file, "recipes")
                .add(jsonMapper.readTree("""
                        {"key":"%s","kind":%s,"name":"Roasted chana","cuisine":"Snack","prepMinutes":0,
                         "cookMinutes":0,"difficulty":"EASY","servings":1,
                         "ingredients":[{"ingredientKey":"chickpeas","quantityG":40,"estimated":true}],
                         "steps":%s}
                        """.formatted(key, kind == null ? "null" : "\"" + kind + "\"", stepsJson)));
        return file;
    }

    @Test
    void aRecipeWithoutAKindIsAMeal() throws Exception {
        importSample();

        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE kind = 'MEAL'"))
                .isEqualTo(5);
    }

    @Test
    void aSnackOptionMayHaveNoStepsAndKeepsItsKind() throws Exception {
        HttpResponse<String> response = importAsOperator(fileWithRecipe("roasted-chana", "SNACK_OPTION", "[]"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE kind = 'SNACK_OPTION'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM catalogue.recipe_step")).isZero();
    }

    @Test
    void aMealOrDrinkWithoutStepsIsRefused() throws Exception {
        for (String kind : new String[] {null, "MEAL", "DRINK", "SIDE_DISH"}) {
            HttpResponse<String> response = importAsOperator(fileWithRecipe("no-steps", kind, "[]"));

            assertThat(response.statusCode()).as(String.valueOf(kind)).isEqualTo(422);
            assertThat(json(response).get("problems").toString()).contains("needs at least one step");
        }
        assertThat(count("SELECT count(*) FROM catalogue.recipe")).isZero();
    }
}
