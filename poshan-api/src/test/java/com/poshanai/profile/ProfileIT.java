package com.poshanai.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.catalogue.CatalogueIntegrationTest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class ProfileIT extends CatalogueIntegrationTest {

    private static final String PROFILE = "/api/v1/me/profile";

    private UUID ghee;
    private UUID salt;

    @BeforeEach
    void publishOneRecipe() throws Exception {
        importSample();
        publishAllIngredientsAndRecipe("jeera-rice");
        ghee = ingredientId("ghee");
        salt = ingredientId("salt");
    }

    private String body(String diet, Integer minutes, String cuisinesJson, String ingredientIdsJson) {
        return "{\"diet\":\"" + diet + "\",\"maxCookingMinutes\":" + minutes + ",\"cuisines\":" + cuisinesJson
                + ",\"excludedIngredientIds\":" + ingredientIdsJson + "}";
    }

    private HttpResponse<String> save(String user, String json) throws Exception {
        return call("PUT", PROFILE, user, json);
    }

    @Test
    void aPersonWhoSavedNothingGetsTheDefaults() throws Exception {
        JsonNode profile = json(get(PROFILE, "carol"));

        assertThat(profile.get("diet").asText()).isEqualTo("ANY");
        assertThat(profile.get("maxCookingMinutes").isNull()).isTrue();
        assertThat(profile.get("cuisines").size()).isZero();
        assertThat(profile.get("excludedIngredients").size()).isZero();
    }

    @Test
    void preferencesAreSavedAndReadBackWithCatalogueSpellingAndNames() throws Exception {
        HttpResponse<String> response =
                save("alice", body("VEGAN", 30, "[\"north indian\"]", "[\"" + ghee + "\",\"" + salt + "\"]"));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode profile = json(get(PROFILE, "alice"));
        assertThat(profile.get("diet").asText()).isEqualTo("VEGAN");
        assertThat(profile.get("maxCookingMinutes").asInt()).isEqualTo(30);
        assertThat(profile.get("cuisines").toString()).isEqualTo("[\"North Indian\"]");
        assertThat(profile.get("excludedIngredients").toString())
                .contains("Ghee")
                .contains("Salt");
    }

    @Test
    void savingReplacesEverythingSoWhatIsSentIsWhatIsStored() throws Exception {
        save("alice", body("VEGAN", 30, "[\"North Indian\"]", "[\"" + ghee + "\"]"));

        save("alice", body("ANY", null, "[]", "[]"));

        JsonNode profile = json(get(PROFILE, "alice"));
        assertThat(profile.get("diet").asText()).isEqualTo("ANY");
        assertThat(profile.get("maxCookingMinutes").isNull()).isTrue();
        assertThat(profile.get("cuisines").size()).isZero();
        assertThat(profile.get("excludedIngredients").size()).isZero();
        assertThat(count("SELECT count(*) FROM profile.food_profile")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM profile.profile_excluded_ingredient"))
                .isZero();
    }

    @Test
    void nobodyElseSeesOrChangesMyPreferences() throws Exception {
        save("alice", body("VEGAN", 20, "[\"North Indian\"]", "[\"" + ghee + "\"]"));
        UUID aliceId =
                UUID.fromString(json(get("/api/v1/me", "alice")).get("userId").asText());

        // Another person and even the operator see only their own (here: the defaults).
        for (String user : new String[] {"bob", "operator"}) {
            JsonNode other = json(get(PROFILE, user));
            assertThat(other.get("diet").asText()).as(user).isEqualTo("ANY");
            assertThat(other.get("excludedIngredients").size()).as(user).isZero();
        }
        // A request cannot name someone else: an id in the body or the path changes nothing.
        HttpResponse<String> naming = save(
                "bob",
                "{\"userId\":\"" + aliceId
                        + "\",\"diet\":\"VEGETARIAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");
        assertThat(naming.statusCode()).isEqualTo(200);
        assertThat(get(PROFILE + "/" + aliceId, "bob").statusCode()).isIn(404, 405);
        assertThat(json(get(PROFILE, "alice")).get("diet").asText()).isEqualTo("VEGAN");
        assertThat(count("SELECT count(*) FROM profile.food_profile WHERE user_id = ?", aliceId))
                .isEqualTo(1);
    }

    @Test
    void withoutATokenThereIsNothing() throws Exception {
        assertThat(get(PROFILE).statusCode()).isEqualTo(401);
        assertThat(http.send(
                                java.net.http.HttpRequest.newBuilder(api(PROFILE))
                                        .header("Content-Type", "application/json")
                                        .PUT(java.net.http.HttpRequest.BodyPublishers.ofString(
                                                body("ANY", null, "[]", "[]")))
                                        .build(),
                                HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isIn(401, 403);
        assertThat(count("SELECT count(*) FROM profile.food_profile")).isZero();
    }

    @Test
    void badInputIsRefusedAndNothingIsSaved() throws Exception {
        String[] bad = {
            "{\"cuisines\":[],\"excludedIngredientIds\":[]}",
            body("PESCATARIAN", null, "[]", "[]"),
            body("ANY", 4, "[]", "[]"),
            body("ANY", 481, "[]", "[]"),
            body("ANY", null, "[\"Martian\"]", "[]"),
            body("ANY", null, "[]", "[\"" + UUID.randomUUID() + "\"]"),
            body("ANY", null, "[]", "[\"" + ingredientId("toor-dal") + "\"]"),
        };
        for (String json : bad) {
            assertThat(save("alice", json).statusCode()).as(json).isEqualTo(400);
        }
        assertThat(count("SELECT count(*) FROM profile.food_profile")).isZero();
    }

    @Test
    void aSaveIsAuditedWithoutWhatWasSavedAndNeverLogged(CapturedOutput output) throws Exception {
        int before = count("SELECT count(*) FROM audit.audit_event WHERE action = 'PROFILE_UPDATED'");

        save("alice", body("VEGAN", 25, "[\"North Indian\"]", "[\"" + ghee + "\"]"));

        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'PROFILE_UPDATED'"))
                .isEqualTo(before + 1);
        String metadata = jdbcTemplate.queryForObject(
                "SELECT metadata::text FROM audit.audit_event WHERE action = 'PROFILE_UPDATED'"
                        + " ORDER BY occurred_at DESC LIMIT 1",
                String.class);
        assertThat(metadata).isEqualTo("{}");
        assertThat(output.getAll())
                .contains("A food profile was saved")
                .doesNotContain("North Indian")
                .doesNotContain("VEGAN")
                .doesNotContain(ghee.toString());
    }

    @Test
    void anExcludedIngredientThatLeavesThePublishedCatalogueStillShowsByNameButCannotBeKept() throws Exception {
        save("alice", body("ANY", null, "[]", "[\"" + ghee + "\"]"));
        setStatus("recipes", recipeId("jeera-rice"), "DRAFT");
        setStatus("ingredients", ghee, "DRAFT");

        JsonNode profile = json(get(PROFILE, "alice"));
        HttpResponse<String> resave = save("alice", body("ANY", null, "[]", "[\"" + ghee + "\"]"));

        assertThat(profile.get("excludedIngredients").toString()).contains("Ghee");
        assertThat(resave.statusCode()).isEqualTo(400);
        assertThat(resave.body()).contains("Remove it");
    }

    @Test
    void thePickersListOnlyPublishedIngredientsAndCuisines() throws Exception {
        assertThat(names("/api/v1/ingredients?q=GHE")).containsExactly("Ghee");
        assertThat(names("/api/v1/ingredients")).containsExactlyInAnyOrder("Ghee", "Basmati rice", "Salt");
        assertThat(names("/api/v1/ingredients?q=toor")).isEmpty();
        assertThat(names("/api/v1/ingredients?q=%25")).isEmpty();
        assertThat(json(get("/api/v1/cuisines", "alice")).toString()).isEqualTo("[\"North Indian\"]");
        assertThat(get("/api/v1/ingredients").statusCode()).isEqualTo(401);
        // Only an id and a name: nothing about the ingredient's review state or composition.
        assertThat(json(get("/api/v1/ingredients?q=ghee", "alice")).get(0).size())
                .isEqualTo(2);
    }

    private java.util.List<String> names(String path) throws Exception {
        java.util.List<String> names = new java.util.ArrayList<>();
        json(get(path, "alice")).forEach(option -> names.add(option.get("name").asText()));
        return names;
    }
}
