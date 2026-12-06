package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class AttributeIT extends CatalogueIntegrationTest {

    private static final String CLASSES = "/api/v1/operator/attribute-classes";
    private static final String CATEGORIES = "/api/v1/operator/categories";

    private UUID breakfast;
    private UUID lunch;
    private UUID gutHealth;
    private UUID fibre;
    private UUID fermented;

    @BeforeEach
    void loadSampleAndADefinition() throws Exception {
        importSample();
        breakfast = category("Breakfast");
        lunch = category("Lunch");
        gutHealth = idOf(
                call("POST", CLASSES, "operator", "{\"name\":\"Gut health\",\"categoryIds\":[\"" + breakfast + "\"]}"),
                "Gut health");
        fibre = attribute(gutHealth, "Fibre", "SINGLE", "[\"Low\",\"Medium\",\"High\"]");
        fermented = attribute(gutHealth, "Fermented", "YES_NO", "[]");
    }

    @Test
    void theOperatorDefinesAttributesAndSetsValuesOnARecipeThatTheClassAppliesTo() throws Exception {
        classify("sambar", breakfast);

        HttpResponse<String> response = describe("sambar", option(fibre, "High"), option(fermented, "Yes"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(json(response).get("attributeOptionIds").size()).isEqualTo(2);
        assertThat(json(get("/api/v1/attribute-classes", "alice"))
                        .get(0)
                        .get("attributes")
                        .size())
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'RECIPE_DESCRIBED'"))
                .isPositive();
    }

    @Test
    void valuesNeedAClassThatAppliesAndASingleChoiceTakesOneValue() throws Exception {
        classify("sambar", lunch);
        assertThat(describe("sambar", option(fibre, "High")).statusCode())
                .as("the class is attached to Breakfast, not Lunch")
                .isEqualTo(409);

        classify("sambar", breakfast);
        assertThat(describe("sambar", option(fibre, "High"), option(fibre, "Low"))
                        .statusCode())
                .as("a single choice takes one value")
                .isEqualTo(409);
        assertThat(describe("sambar", UUID.randomUUID()).statusCode()).isEqualTo(404);
    }

    @Test
    void aMultiChoiceTakesSeveralAndChangingCategoriesDropsValuesThatNoLongerApply() throws Exception {
        UUID occasion = attribute(gutHealth, "Good for", "MULTI", "[\"Fasting\",\"Festival\"]");
        classify("sambar", breakfast);
        assertThat(describe("sambar", option(occasion, "Fasting"), option(occasion, "Festival"), option(fibre, "Low"))
                        .statusCode())
                .isEqualTo(200);

        classify("sambar", lunch);

        assertThat(json(get(OPERATOR_RECIPES + "/" + recipeId("sambar"), "operator"))
                        .get("attributeOptionIds")
                        .size())
                .isZero();
    }

    @Test
    void anOptionInUseCannotBeRemovedAndNeitherCanItsAttributeOrItsCategory() throws Exception {
        classify("sambar", breakfast);
        assertThat(describe("sambar", option(fibre, "High")).statusCode()).isEqualTo(200);

        String keepOnlyLow =
                "{\"name\":\"Fibre\",\"options\":[{\"id\":\"" + option(fibre, "Low") + "\",\"label\":\"Low\"}]}";
        assertThat(call("PUT", "/api/v1/operator/attributes/" + fibre, "operator", keepOnlyLow)
                        .statusCode())
                .isEqualTo(409);
        assertThat(call("DELETE", "/api/v1/operator/attributes/" + fibre, "operator", null)
                        .statusCode())
                .isEqualTo(409);
        assertThat(call("DELETE", CLASSES + "/" + gutHealth, "operator", null).statusCode())
                .as("the class still has attributes")
                .isEqualTo(409);
        classifyNone("sambar");
        assertThat(call("DELETE", CATEGORIES + "/" + breakfast, "operator", null)
                        .statusCode())
                .as("a class is attached to the category")
                .isEqualTo(409);
    }

    @Test
    void familiesFilterPublishedRecipesByValue_anyWithinOneAttributeAndAllAcross() throws Exception {
        classify("sambar", breakfast);
        classify("palak-paneer", breakfast);
        assertThat(describe("sambar", option(fibre, "High"), option(fermented, "Yes"))
                        .statusCode())
                .isEqualTo(200);
        assertThat(describe("palak-paneer", option(fibre, "Low"), option(fermented, "No"))
                        .statusCode())
                .isEqualTo(200);
        publishAllIngredientsAndRecipe("sambar");
        publishAllIngredientsAndRecipe("palak-paneer");

        String highOrLow = "attribute=" + option(fibre, "High") + "&attribute=" + option(fibre, "Low");
        assertThat(json(get("/api/v1/recipes?" + highOrLow, "alice")).size()).isEqualTo(2);
        assertThat(json(get("/api/v1/recipes?" + highOrLow + "&attribute=" + option(fermented, "Yes"), "alice"))
                        .get(0)
                        .get("name")
                        .asText())
                .isEqualTo("Sambar");
        assertThat(json(get("/api/v1/recipes?attribute=" + UUID.randomUUID(), "alice"))
                        .size())
                .isZero();
    }

    @Test
    void aMemberMayReadDefinitionsButNotChangeThemOrValues() throws Exception {
        assertThat(get("/api/v1/attribute-classes", "alice").statusCode()).isEqualTo(200);
        assertThat(get(CLASSES, "alice").statusCode()).isIn(403, 404, 405);
        assertThat(call("POST", CLASSES, "alice", "{\"name\":\"Sneaky\",\"categoryIds\":[]}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("PUT", CLASSES + "/" + gutHealth, "alice", "{\"name\":\"X\",\"categoryIds\":[]}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", "/api/v1/operator/attributes/" + fibre, "alice", null)
                        .statusCode())
                .isEqualTo(403);
        assertThat(call(
                                "PUT",
                                OPERATOR_RECIPES + "/" + recipeId("sambar") + "/attributes",
                                "alice",
                                "{\"optionIds\":[]}")
                        .statusCode())
                .isEqualTo(403);
    }

    private UUID category(String name) throws Exception {
        return idOf(call("POST", CATEGORIES, "operator", "{\"name\":\"" + name + "\"}"), name);
    }

    private UUID attribute(UUID classId, String name, String kind, String labels) throws Exception {
        HttpResponse<String> response = call(
                "POST",
                CLASSES + "/" + classId + "/attributes",
                "operator",
                "{\"name\":\"" + name + "\",\"kind\":\"" + kind + "\",\"labels\":" + labels + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        for (JsonNode attributeClass : json(response)) {
            for (JsonNode attribute : attributeClass.get("attributes")) {
                if (attribute.get("name").asText().equals(name)) {
                    return UUID.fromString(attribute.get("id").asText());
                }
            }
        }
        throw new AssertionError(name + " is not in " + response.body());
    }

    private UUID option(UUID attributeId, String label) throws Exception {
        for (JsonNode attributeClass : json(get("/api/v1/attribute-classes", "operator"))) {
            for (JsonNode attribute : attributeClass.get("attributes")) {
                if (attribute.get("id").asText().equals(attributeId.toString())) {
                    for (JsonNode option : attribute.get("options")) {
                        if (option.get("label").asText().equals(label)) {
                            return UUID.fromString(option.get("id").asText());
                        }
                    }
                }
            }
        }
        throw new AssertionError("No option " + label);
    }

    private UUID idOf(HttpResponse<String> response, String name) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        for (JsonNode node : json(response)) {
            if (node.get("name").asText().equals(name)) {
                return UUID.fromString(node.get("id").asText());
            }
        }
        throw new AssertionError(name + " is not in " + response.body());
    }

    private HttpResponse<String> describe(String recipeKey, UUID... optionIds) throws Exception {
        String ids = String.join(
                ",",
                java.util.Arrays.stream(optionIds).map(id -> "\"" + id + "\"").toList());
        return call(
                "PUT",
                OPERATOR_RECIPES + "/" + recipeId(recipeKey) + "/attributes",
                "operator",
                "{\"optionIds\":[" + ids + "]}");
    }

    private void classify(String recipeKey, UUID category) throws Exception {
        HttpResponse<String> response = call(
                "PUT",
                OPERATOR_RECIPES + "/" + recipeId(recipeKey) + "/categories",
                "operator",
                "{\"categoryIds\":[\"" + category + "\"]}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private void classifyNone(String recipeKey) throws Exception {
        assertThat(call(
                                "PUT",
                                OPERATOR_RECIPES + "/" + recipeId(recipeKey) + "/categories",
                                "operator",
                                "{\"categoryIds\":[]}")
                        .statusCode())
                .isEqualTo(200);
    }
}
