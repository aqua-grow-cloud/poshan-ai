package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

class CategoryIT extends CatalogueIntegrationTest {

    private static final String CATEGORIES = "/api/v1/operator/categories";

    @BeforeEach
    void loadSample() throws Exception {
        importSample();
    }

    @Test
    void theOperatorBuildsATreeAndPutsRecipesInIt() throws Exception {
        UUID breakfast = create("Breakfast", null);
        UUID southIndian = create("South Indian", breakfast);

        classify("sambar", southIndian);

        JsonNode tree = json(get(CATEGORIES, "operator"));
        assertThat(countOf(tree, breakfast))
                .as("a parent counts what is below it")
                .isEqualTo(1);
        assertThat(countOf(tree, southIndian)).isEqualTo(1);
        assertThat(parentOf(tree, southIndian)).isEqualTo(breakfast.toString());
        assertThat(json(get(OPERATOR_RECIPES + "/" + recipeId("sambar"), "operator"))
                        .get("categoryIds")
                        .toString())
                .contains(southIndian.toString());
        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'RECIPE_CLASSIFIED'"))
                .isPositive();
    }

    @Test
    void aCategoryCanBeRenamedAndMovedButNotUnderItsOwnChild() throws Exception {
        UUID lunch = create("Lunch", null);
        UUID rice = create("Rice dishes", lunch);
        UUID dinner = create("Dinner", null);

        assertThat(update(rice, "Rice meals", dinner).statusCode()).isEqualTo(200);
        assertThat(parentOf(json(get(CATEGORIES, "operator")), rice)).isEqualTo(dinner.toString());

        HttpResponse<String> loop = update(dinner, "Dinner", rice);
        assertThat(loop.statusCode()).isEqualTo(409);
        assertThat(loop.body()).contains("cannot go under itself");
    }

    @Test
    void twoSiblingsCannotShareANameButTwoParentsCanHaveTheSameChildName() throws Exception {
        UUID lunch = create("Lunch", null);
        UUID dinner = create("Dinner", null);
        create("Rice", lunch);

        HttpResponse<String> twice = post(CATEGORIES, "{\"name\":\"  rice \",\"parentId\":\"" + lunch + "\"}");
        assertThat(twice.statusCode()).isEqualTo(409);

        assertThat(post(CATEGORIES, "{\"name\":\"Rice\",\"parentId\":\"" + dinner + "\"}")
                        .statusCode())
                .isEqualTo(200);
    }

    @Test
    void aCategoryWithChildrenOrRecipesCannotBeDeleted() throws Exception {
        UUID lunch = create("Lunch", null);
        UUID rice = create("Rice", lunch);
        classify("sambar", rice);

        assertThat(call("DELETE", CATEGORIES + "/" + lunch, "operator", null).statusCode())
                .isEqualTo(409);
        assertThat(call("DELETE", CATEGORIES + "/" + rice, "operator", null).statusCode())
                .isEqualTo(409);

        classifyNothing("sambar");
        assertThat(call("DELETE", CATEGORIES + "/" + rice, "operator", null).statusCode())
                .isEqualTo(200);
        assertThat(call("DELETE", CATEGORIES + "/" + lunch, "operator", null).statusCode())
                .isEqualTo(200);
    }

    @Test
    void unknownIdsAreNotFoundAndAMemberMayOnlyBrowse() throws Exception {
        UUID lunch = create("Lunch", null);

        HttpResponse<String> unknownCategory = put(
                OPERATOR_RECIPES + "/" + recipeId("sambar") + "/categories",
                "{\"categoryIds\":[\"" + UUID.randomUUID() + "\"]}");
        assertThat(unknownCategory.statusCode()).isEqualTo(404);
        assertThat(put(
                                OPERATOR_RECIPES + "/" + UUID.randomUUID() + "/categories",
                                "{\"categoryIds\":[\"" + lunch + "\"]}")
                        .statusCode())
                .isEqualTo(404);

        assertThat(get(CATEGORIES, "alice").statusCode()).isEqualTo(403);
        assertThat(call("POST", CATEGORIES, "alice", "{\"name\":\"Sneaky\"}").statusCode())
                .isEqualTo(403);
        assertThat(call("PUT", CATEGORIES + "/" + lunch, "alice", "{\"name\":\"Sneaky\"}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", CATEGORIES + "/" + lunch, "alice", null).statusCode())
                .isEqualTo(403);
        assertThat(call(
                                "PUT",
                                OPERATOR_RECIPES + "/" + recipeId("sambar") + "/categories",
                                "alice",
                                "{\"categoryIds\":[]}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(get("/api/v1/categories", "alice").statusCode()).isEqualTo(200);
    }

    @Test
    void familiesSeeOnlyPublishedRecipesInTheTreeAndCanFilterByAParent() throws Exception {
        UUID breakfast = create("Breakfast", null);
        UUID southIndian = create("South Indian", breakfast);
        classify("sambar", southIndian);
        classify("palak-paneer", southIndian);
        publishAllIngredientsAndRecipe("sambar");

        JsonNode tree = json(get("/api/v1/categories", "alice"));
        assertThat(countOf(tree, breakfast)).isEqualTo(1);
        assertThat(countOf(json(get(CATEGORIES, "operator")), breakfast)).isEqualTo(2);

        JsonNode underParent = json(get("/api/v1/recipes?category=" + breakfast, "alice"));
        assertThat(underParent.size()).isEqualTo(1);
        assertThat(underParent.get(0).get("name").asText()).isEqualTo("Sambar");
        assertThat(json(get("/api/v1/recipes?category=" + UUID.randomUUID(), "alice"))
                        .size())
                .isZero();
    }

    @Test
    void anImportCreatesCategoriesAndPutsRecipesInThemAndRunningItAgainChangesNothing() throws Exception {
        ObjectNode file = sampleFile();
        array(file, "recipes").forEach(recipe -> {
            if (recipe.get("key").asText().equals("sambar")) {
                ((ObjectNode) recipe).putArray("categories").add("south-indian");
            }
        });
        array(file, "categories", jsonMapper)
                .add(jsonMapper.createObjectNode().put("key", "breakfast").put("name", "Breakfast"))
                .add(jsonMapper
                        .createObjectNode()
                        .put("key", "south-indian")
                        .put("name", "South Indian")
                        .put("parentKey", "breakfast"));

        assertThat(importAsOperator(file).statusCode()).isEqualTo(200);
        assertThat(importAsOperator(file).statusCode()).isEqualTo(200);

        assertThat(count("SELECT count(*) FROM catalogue.category")).isEqualTo(2);
        assertThat(count(
                        "SELECT count(*) FROM catalogue.recipe_category rc JOIN catalogue.recipe r ON r.id = rc.recipe_id"
                                + " WHERE r.import_key = 'sambar'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM catalogue.category c JOIN catalogue.category p ON p.id = c.parent_id"
                        + " WHERE c.import_key = 'south-indian' AND p.import_key = 'breakfast'"))
                .isEqualTo(1);
    }

    @Test
    void anImportThatNamesAnUnknownOrCyclicCategoryOrMovesOneIsRefusedWholly() throws Exception {
        ObjectNode unknown = sampleFile();
        array(unknown, "recipes")
                .forEach(recipe -> ((ObjectNode) recipe).putArray("categories").add("nowhere"));
        HttpResponse<String> refusedUnknown = importAsOperator(unknown);
        assertThat(refusedUnknown.statusCode()).isEqualTo(422);
        assertThat(refusedUnknown.body()).contains("neither in the file nor in the catalogue");

        ObjectNode cyclic = sampleFile();
        array(cyclic, "categories", jsonMapper)
                .add(jsonMapper
                        .createObjectNode()
                        .put("key", "a")
                        .put("name", "A")
                        .put("parentKey", "b"))
                .add(jsonMapper
                        .createObjectNode()
                        .put("key", "b")
                        .put("name", "B")
                        .put("parentKey", "a"));
        assertThat(importAsOperator(cyclic).body()).contains("is its own ancestor");

        ObjectNode first = sampleFile();
        array(first, "categories", jsonMapper)
                .add(jsonMapper.createObjectNode().put("key", "lunch").put("name", "Lunch"))
                .add(jsonMapper
                        .createObjectNode()
                        .put("key", "rice")
                        .put("name", "Rice")
                        .put("parentKey", "lunch"));
        assertThat(importAsOperator(first).statusCode()).isEqualTo(200);

        ObjectNode moved = sampleFile();
        array(moved, "categories", jsonMapper)
                .add(jsonMapper.createObjectNode().put("key", "lunch").put("name", "Lunch"))
                .add(jsonMapper.createObjectNode().put("key", "rice").put("name", "Rice"));
        HttpResponse<String> refusedMove = importAsOperator(moved);
        assertThat(refusedMove.statusCode()).isEqualTo(422);
        assertThat(refusedMove.body()).contains("different parent");
        assertThat(count("SELECT count(*) FROM catalogue.category")).isEqualTo(2);
    }

    private UUID create(String name, UUID parent) throws Exception {
        String body = "{\"name\":\"" + name + "\"" + (parent == null ? "" : ",\"parentId\":\"" + parent + "\"") + "}";
        HttpResponse<String> response = post(CATEGORIES, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM catalogue.category WHERE name = ? AND parent_id IS NOT DISTINCT FROM ?",
                String.class,
                name,
                parent));
    }

    private HttpResponse<String> update(UUID id, String name, UUID parent) throws Exception {
        return put(
                CATEGORIES + "/" + id,
                "{\"name\":\"" + name + "\"" + (parent == null ? "" : ",\"parentId\":\"" + parent + "\"") + "}");
    }

    private void classify(String recipeKey, UUID category) throws Exception {
        HttpResponse<String> response = put(
                OPERATOR_RECIPES + "/" + recipeId(recipeKey) + "/categories",
                "{\"categoryIds\":[\"" + category + "\"]}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private void classifyNothing(String recipeKey) throws Exception {
        assertThat(put(OPERATOR_RECIPES + "/" + recipeId(recipeKey) + "/categories", "{\"categoryIds\":[]}")
                        .statusCode())
                .isEqualTo(200);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return call("POST", path, "operator", body);
    }

    private HttpResponse<String> put(String path, String body) throws Exception {
        return call("PUT", path, "operator", body);
    }

    private static int countOf(JsonNode tree, UUID id) {
        return node(tree, id).get("recipeCount").asInt();
    }

    private static String parentOf(JsonNode tree, UUID id) {
        JsonNode parent = node(tree, id).get("parentId");
        return parent == null || parent.isNull() ? null : parent.asText();
    }

    private static JsonNode node(JsonNode tree, UUID id) {
        for (JsonNode category : tree) {
            if (category.get("id").asText().equals(id.toString())) {
                return category;
            }
        }
        throw new AssertionError("Category " + id + " is not in " + tree);
    }

    private static tools.jackson.databind.node.ArrayNode array(
            ObjectNode file, String name, tools.jackson.databind.json.JsonMapper mapper) {
        return file.has(name) ? (tools.jackson.databind.node.ArrayNode) file.get(name) : file.putArray(name);
    }
}
