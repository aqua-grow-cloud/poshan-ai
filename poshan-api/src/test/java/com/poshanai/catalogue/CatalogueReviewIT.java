package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CatalogueReviewIT extends CatalogueIntegrationTest {

    @BeforeEach
    void loadSample() throws Exception {
        importSample();
    }

    @Test
    void theOperatorListsRecipesAndIngredientsByStatus() throws Exception {
        assertThat(json(get(OPERATOR_RECIPES, "operator")).size()).isEqualTo(5);
        assertThat(json(get(OPERATOR_RECIPES + "?status=PUBLISHED", "operator")).size())
                .isZero();
        assertThat(json(get(OPERATOR_INGREDIENTS + "?status=DRAFT", "operator")).size())
                .isEqualTo(15);
        assertThat(json(get(OPERATOR_RECIPES, "operator"))
                        .get(0)
                        .get("totalMinutes")
                        .asInt())
                .isPositive();
    }

    @Test
    void aRecipeDetailShowsWhatNeedsAttention() throws Exception {
        JsonNode detail = json(get(OPERATOR_RECIPES + "/" + recipeId("sambar"), "operator"));

        assertThat(detail.get("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.get("ingredients").size()).isEqualTo(8);
        assertThat(detail.get("ingredients").get(0).get("ingredientName").asText())
                .isEqualTo("Toor dal");
        assertThat(detail.get("steps").size()).isEqualTo(3);
        assertThat(detail.get("warnings").toString())
                .contains("'Toor dal' is DRAFT")
                .contains("'Curry leaves' has no composition data")
                .contains("The amount of 'Curry leaves' is an estimate");
    }

    @Test
    void aRecipeCannotBePublishedBeforeItsIngredientsAre() throws Exception {
        UUID sambar = recipeId("sambar");
        assertThat(setStatus("recipes", sambar, "REVIEWED").statusCode()).isEqualTo(200);

        HttpResponse<String> response = setStatus("recipes", sambar, "PUBLISHED");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("Publish the ingredients first").contains("Toor dal");
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE status = 'PUBLISHED'"))
                .isZero();
    }

    @Test
    void publishingStoresTheDietTagsWorkedOutFromTheIngredients() throws Exception {
        publishAllIngredientsAndRecipe("sambar");
        publishAllIngredientsAndRecipe("palak-paneer");
        publishAllIngredientsAndRecipe("chicken-curry");

        assertThat(tags("sambar")).containsExactlyInAnyOrder("VEGAN", "VEGETARIAN");
        assertThat(tags("palak-paneer")).containsExactly("VEGETARIAN");
        assertThat(tags("chicken-curry")).isEmpty();
        assertThat(json(get(OPERATOR_RECIPES + "/" + recipeId("sambar"), "operator"))
                        .get("dietTags")
                        .toString())
                .contains("VEGAN");
    }

    @Test
    void statusesMoveOneStepAtATimeAndBackToDraftClearsPublication() throws Exception {
        UUID jeera = recipeId("jeera-rice");

        assertThat(setStatus("recipes", jeera, "PUBLISHED").statusCode()).isEqualTo(409);
        publishAllIngredientsAndRecipe("jeera-rice");
        assertThat(setStatus("recipes", jeera, "REVIEWED").statusCode()).isEqualTo(409);
        assertThat(setStatus("recipes", jeera, "DRAFT").statusCode()).isEqualTo(200);

        assertThat(count("""
                        SELECT count(*) FROM catalogue.recipe
                        WHERE import_key = 'jeera-rice' AND status = 'DRAFT'
                          AND published_at IS NULL AND reviewed_by IS NULL
                        """)).isEqualTo(1);
        assertThat(tags("jeera-rice")).isEmpty();
    }

    @Test
    void anIngredientUsedByAPublishedRecipeCannotGoBackToDraft() throws Exception {
        publishAllIngredientsAndRecipe("jeera-rice");
        UUID rice = ingredientId("basmati-rice");

        HttpResponse<String> blocked = setStatus("ingredients", rice, "DRAFT");
        assertThat(setStatus("recipes", recipeId("jeera-rice"), "DRAFT").statusCode())
                .isEqualTo(200);
        HttpResponse<String> allowed = setStatus("ingredients", rice, "DRAFT");

        assertThat(blocked.statusCode()).isEqualTo(409);
        assertThat(blocked.body()).contains("published recipe uses this ingredient");
        assertThat(allowed.statusCode()).isEqualTo(200);
    }

    @Test
    void anIngredientDetailShowsItsSourceAndMissingValues() throws Exception {
        JsonNode ghee = json(get(OPERATOR_INGREDIENTS + "/" + ingredientId("ghee"), "operator"));
        JsonNode curryLeaves = json(get(OPERATOR_INGREDIENTS + "/" + ingredientId("curry-leaves"), "operator"));

        assertThat(ghee.get("composition").get("sourceName").asText()).isEqualTo("TEST-ONLY");
        assertThat(ghee.get("composition").get("sourceRecordRef").asText()).isEqualTo("T-010");
        assertThat(ghee.get("composition").get("fibreG").isNull()).isTrue();
        assertThat(ghee.get("warnings").toString()).contains("Some composition values are missing");
        assertThat(ghee.get("allergens").toString()).contains("MILK");
        assertThat(curryLeaves.get("composition").isNull()).isTrue();
        assertThat(curryLeaves.get("warnings").toString()).contains("no composition data");
    }

    @Test
    void everyStatusChangeIsAudited() throws Exception {
        int before = count("SELECT count(*) FROM audit.audit_event WHERE action = 'RECIPE_STATUS_CHANGED'");

        setStatus("recipes", recipeId("sambar"), "REVIEWED");

        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'RECIPE_STATUS_CHANGED'"))
                .isEqualTo(before + 1);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT metadata::text FROM audit.audit_event WHERE action = 'RECIPE_STATUS_CHANGED'"
                                + " ORDER BY occurred_at DESC LIMIT 1",
                        String.class))
                .contains("\"from\"")
                .contains("DRAFT")
                .contains("REVIEWED");
    }

    @Test
    void unknownIdsAreNotFoundAndNobodyButTheOperatorMayReview() throws Exception {
        UUID unknown = UUID.randomUUID();
        assertThat(get(OPERATOR_RECIPES + "/" + unknown, "operator").statusCode())
                .isEqualTo(404);
        assertThat(get(OPERATOR_INGREDIENTS + "/" + unknown, "operator").statusCode())
                .isEqualTo(404);
        assertThat(setStatus("recipes", unknown, "REVIEWED").statusCode()).isEqualTo(404);

        UUID sambar = recipeId("sambar");
        UUID dal = ingredientId("toor-dal");
        for (String path : new String[] {
            OPERATOR_RECIPES, OPERATOR_RECIPES + "/" + sambar, OPERATOR_INGREDIENTS, OPERATOR_INGREDIENTS + "/" + dal
        }) {
            assertThat(get(path, "alice").statusCode()).as(path).isEqualTo(403);
            assertThat(get(path).statusCode()).as(path).isEqualTo(401);
        }
        assertThat(call("POST", OPERATOR_RECIPES + "/" + sambar + "/status", "alice", "{\"status\":\"REVIEWED\"}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("POST", OPERATOR_INGREDIENTS + "/" + dal + "/status", "alice", "{\"status\":\"REVIEWED\"}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE status <> 'DRAFT'"))
                .isZero();
    }

    private java.util.List<String> tags(String recipeKey) {
        return jdbcTemplate.queryForList(
                "SELECT t.tag FROM catalogue.recipe_diet_tag t JOIN catalogue.recipe r ON r.id = t.recipe_id"
                        + " WHERE r.import_key = ?",
                String.class,
                recipeKey);
    }

    @Test
    void aSnackOptionWithoutStepsCanBePublished() throws Exception {
        var file = sampleFile();
        array(file, "recipes").removeAll();
        array(file, "recipes").add(jsonMapper.readTree("""
                        {"key":"roasted-chana","kind":"SNACK_OPTION","name":"Roasted chana","cuisine":"Snack",
                         "prepMinutes":0,"cookMinutes":0,"difficulty":"EASY","servings":1,
                         "ingredients":[{"ingredientKey":"chickpeas","quantityG":40,"estimated":true}],
                         "steps":[]}
                        """));
        assertThat(importAsOperator(file).statusCode()).isEqualTo(200);

        publishAllIngredientsAndRecipe("roasted-chana");

        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE import_key = 'roasted-chana'"
                        + " AND status = 'PUBLISHED' AND kind = 'SNACK_OPTION'"))
                .isEqualTo(1);
    }

    @Test
    void theOperatorMovesManyIngredientsOneStepAtOnce() throws Exception {
        String ids = idsOf("SELECT id FROM catalogue.ingredient");
        int auditedBefore = count("SELECT count(*) FROM audit.audit_event WHERE action = 'INGREDIENT_STATUS_CHANGED'");

        HttpResponse<String> reviewed = bulk(ids, "REVIEWED");
        HttpResponse<String> published = bulk(ids, "PUBLISHED");

        assertThat(reviewed.statusCode()).as(reviewed.body()).isEqualTo(200);
        assertThat(json(reviewed).size()).isEqualTo(15);
        assertThat(json(reviewed).get(0).get("status").asText()).isEqualTo("REVIEWED");
        assertThat(published.statusCode()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient WHERE status = 'PUBLISHED'"))
                .isEqualTo(15);
        // One audit event per ingredient per step; the table is not wiped between tests.
        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'INGREDIENT_STATUS_CHANGED'"))
                .isEqualTo(auditedBefore + 30);
    }

    @Test
    void aBatchWithOneIngredientThatCannotMoveChangesNothingAndNamesIt() throws Exception {
        assertThat(setStatus("ingredients", ingredientId("ghee"), "REVIEWED").statusCode())
                .isEqualTo(200);
        String ids = idsOf("SELECT id FROM catalogue.ingredient WHERE import_key IN ('ghee', 'toor-dal')");

        HttpResponse<String> response = bulk(ids, "REVIEWED");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("Nothing was changed").contains("from REVIEWED to REVIEWED");
        assertThat(count("SELECT count(*) FROM catalogue.ingredient WHERE status = 'REVIEWED'"))
                .isEqualTo(1);
    }

    @Test
    void aBatchCannotSendBackAnIngredientThatAPublishedRecipeUses() throws Exception {
        publishAllIngredientsAndRecipe("jeera-rice");
        String ids = idsOf("SELECT id FROM catalogue.ingredient WHERE import_key = 'basmati-rice'");

        HttpResponse<String> response = bulk(ids, "DRAFT");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("published recipe uses this ingredient");
    }

    @Test
    void aBatchWithAnUnknownIdOrNoIdsIsRefused() throws Exception {
        String unknown = "[\"" + UUID.randomUUID() + "\"]";

        assertThat(bulk(unknown, "REVIEWED").statusCode()).isEqualTo(404);
        assertThat(bulk("[]", "REVIEWED").statusCode()).isEqualTo(400);
        assertThat(call("POST", "/api/v1/operator/ingredients/status", "operator", "{\"ids\":[]}")
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void aBatchIsForOperatorsOnly() throws Exception {
        String ids = idsOf("SELECT id FROM catalogue.ingredient");

        HttpResponse<String> response =
                call("POST", "/api/v1/operator/ingredients/status", "alice", body(ids, "REVIEWED"));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(count("SELECT count(*) FROM catalogue.ingredient WHERE status = 'DRAFT'"))
                .isEqualTo(15);
    }

    private HttpResponse<String> bulk(String idsJson, String status) throws Exception {
        return call("POST", "/api/v1/operator/ingredients/status", "operator", body(idsJson, status));
    }

    private static String body(String idsJson, String status) {
        return "{\"ids\":" + idsJson + ",\"status\":\"" + status + "\"}";
    }

    private String idsOf(String sql) {
        return jdbcTemplate.queryForList(sql, UUID.class).stream()
                .map(id -> "\"" + id + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }
}
