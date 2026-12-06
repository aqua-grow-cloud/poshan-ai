package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Shared helpers for the catalogue tests. The sample file under {@code src/test/resources/catalogue} holds
 * invented, test-only values; it is never loaded outside tests.
 */
public abstract class CatalogueIntegrationTest extends IntegrationTest {

    protected static final String IMPORT = "/api/v1/operator/catalogue/import";
    protected static final String OPERATOR_RECIPES = "/api/v1/operator/recipes";
    protected static final String OPERATOR_INGREDIENTS = "/api/v1/operator/ingredients";

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected JsonMapper jsonMapper;

    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    @BeforeEach
    void wipeCatalogue() {
        // Plans and preferences point at catalogue recipes and ingredients, so they go first.
        for (String table : new String[] {
            "mealplanning.generation_run",
            "mealplanning.meal_plan_entry",
            "mealplanning.meal_plan",
            "profile.profile_excluded_ingredient",
            "profile.profile_cuisine_preference",
            "profile.food_profile",
            "catalogue.recipe_attribute_option",
            "catalogue.recipe_category",
            "catalogue.recipe_diet_tag",
            "catalogue.recipe_step",
            "catalogue.recipe_ingredient",
            // Adapted recipes point at their parents, so they go first.
            "catalogue.recipe WHERE origin = 'AI_ADAPTED'",
            "catalogue.recipe",
            "catalogue.attribute_option",
            "catalogue.attribute",
            "catalogue.attribute_class_category",
            "catalogue.attribute_class",
            "catalogue.category",
            "catalogue.ingredient_allergen",
            "catalogue.ingredient_composition",
            "catalogue.ingredient",
            "catalogue.composition_source"
        }) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }

    protected HttpResponse<String> call(String method, String path, String user, String jsonBody) throws Exception {
        String token = tokens.computeIfAbsent(user, name -> {
            try {
                return accessToken(REALM, name, name + "-test-only");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        return sendWithBearer(method, path, token, jsonBody);
    }

    protected HttpResponse<String> get(String path, String user) throws Exception {
        return call("GET", path, user, null);
    }

    protected JsonNode json(HttpResponse<String> response) {
        return jsonMapper.readTree(response.body());
    }

    protected ObjectNode sampleFile() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/catalogue/sample-catalogue.json")) {
            return (ObjectNode) jsonMapper.readTree(stream);
        }
    }

    protected HttpResponse<String> importAsOperator(JsonNode file) throws Exception {
        return call("POST", IMPORT, "operator", jsonMapper.writeValueAsString(file));
    }

    protected void importSample() throws Exception {
        HttpResponse<String> response = importAsOperator(sampleFile());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    protected UUID recipeId(String key) {
        return jdbcTemplate.queryForObject("SELECT id FROM catalogue.recipe WHERE import_key = ?", UUID.class, key);
    }

    protected UUID ingredientId(String key) {
        return jdbcTemplate.queryForObject("SELECT id FROM catalogue.ingredient WHERE import_key = ?", UUID.class, key);
    }

    protected HttpResponse<String> setStatus(String kind, UUID id, String status) throws Exception {
        return call(
                "POST",
                "/api/v1/operator/" + kind + "/" + id + "/status",
                "operator",
                "{\"status\":\"" + status + "\"}");
    }

    protected void publishAllIngredientsAndRecipe(String recipeKey) throws Exception {
        for (UUID ingredient : jdbcTemplate.queryForList(
                "SELECT DISTINCT ri.ingredient_id FROM catalogue.recipe_ingredient ri"
                        + " JOIN catalogue.recipe r ON r.id = ri.recipe_id WHERE r.import_key = ?",
                UUID.class,
                recipeKey)) {
            if (count("SELECT count(*) FROM catalogue.ingredient WHERE id = ? AND status = 'PUBLISHED'", ingredient)
                    == 1) {
                continue; // shared with a recipe published earlier in the same test
            }
            assertThat(setStatus("ingredients", ingredient, "REVIEWED").statusCode())
                    .isEqualTo(200);
            assertThat(setStatus("ingredients", ingredient, "PUBLISHED").statusCode())
                    .isEqualTo(200);
        }
        UUID recipe = recipeId(recipeKey);
        assertThat(setStatus("recipes", recipe, "REVIEWED").statusCode()).isEqualTo(200);
        HttpResponse<String> published = setStatus("recipes", recipe, "PUBLISHED");
        assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
    }

    protected int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }

    protected static ArrayNode array(JsonNode file, String name) {
        return (ArrayNode) file.get(name);
    }
}
