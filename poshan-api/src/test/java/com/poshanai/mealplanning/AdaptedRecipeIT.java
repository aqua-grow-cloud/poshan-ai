package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

@ExtendWith(OutputCaptureExtension.class)
class AdaptedRecipeIT extends PlanningIntegrationTest {

    private static final String ADAPTATIONS = "/api/v1/me/adaptations";

    private UUID jeera;
    private UUID ghee;
    private UUID rice;
    private UUID oil;
    private UUID tofu;
    private UUID seitan;

    @BeforeEach
    void setUp() throws Exception {
        importSample();
        for (String key : new String[] {"jeera-rice", "aloo-chana", "palak-paneer"}) {
            publishAllIngredientsAndRecipe(key);
        }
        // Two more ingredients that no recipe uses: Tofu is published, Seitan is not.
        ObjectNode extra = jsonMapper.createObjectNode();
        extra.put("formatVersion", 1);
        extra.putArray("sources").addObject().put("name", "TEST-ONLY").put("version", "0");
        var ingredients = extra.putArray("ingredients");
        for (String name : new String[] {"tofu", "seitan"}) {
            ObjectNode ingredient = ingredients.addObject();
            ingredient.put("key", name).put("name", name.substring(0, 1).toUpperCase() + name.substring(1));
            ingredient
                    .put("purchaseChannel", "SUPERMARKET")
                    .put("groceryCategory", "protein")
                    .put("dietClass", "VEGAN");
            ingredient.putArray("allergens");
            ingredient
                    .putObject("composition")
                    .put("sourceName", "TEST-ONLY")
                    .put("sourceVersion", "0")
                    .put("sourceRecordRef", name)
                    .put("proteinG", 12)
                    .put("carbsG", 3)
                    .put("fatG", 6)
                    .put("fibreG", 1);
        }
        assertThat(importAsOperator(extra).statusCode()).isEqualTo(200);
        tofu = ingredientId("tofu");
        seitan = ingredientId("seitan");
        setStatus("ingredients", tofu, "REVIEWED");
        setStatus("ingredients", tofu, "PUBLISHED");

        jeera = recipeId("jeera-rice");
        ghee = ingredientId("ghee");
        rice = ingredientId("basmati-rice");
        oil = ingredientId("rapeseed-oil");
    }

    private void alicAvoids(UUID... ingredients) throws Exception {
        List<String> ids = new ArrayList<>();
        for (UUID id : ingredients) {
            ids.add("\"" + id + "\"");
        }
        saveProfile(
                "alice",
                "{\"diet\":\"ANY\",\"cuisines\":[],\"excludedIngredientIds\":[" + String.join(",", ids) + "]}");
    }

    private static String swap(UUID ingredient, UUID replacement) {
        return "{\"ingredientId\":\"" + ingredient + "\",\"replacementIngredientId\":"
                + (replacement == null ? "null" : "\"" + replacement + "\"") + "}";
    }

    private HttpResponse<String> adapt(String user, UUID recipe, String... swaps) throws Exception {
        return call(
                "POST",
                ADAPTATIONS,
                user,
                "{\"recipeId\":\"" + recipe + "\",\"swaps\":[" + String.join(",", swaps) + "]}");
    }

    private UUID savedAdaptation() throws Exception {
        alicAvoids(ghee);
        HttpResponse<String> response = adapt("alice", jeera, swap(ghee, oil));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }

    private List<String> names(JsonNode cards) {
        List<String> names = new ArrayList<>();
        cards.forEach(card -> names.add(card.get("name").asText()));
        return names;
    }

    @Test
    void theRecipesAPersonCouldAdaptAreTheOnesThatConflictOnlyThroughAnIngredient() throws Exception {
        alicAvoids(ghee);

        JsonNode candidates = json(get(ADAPTATIONS + "/candidates", "alice"));

        assertThat(candidates.size()).isEqualTo(1);
        assertThat(candidates.get(0).get("recipe").get("name").asText()).isEqualTo("Jeera rice");
        assertThat(candidates.get(0).get("conflictingIngredients").toString()).isEqualTo("[\"Ghee\"]");
        // A cooking time that rules the recipe out cannot be adapted away.
        saveProfile(
                "alice",
                "{\"diet\":\"ANY\",\"maxCookingMinutes\":20,\"cuisines\":[],\"excludedIngredientIds\":[\"" + ghee
                        + "\"]}");
        assertThat(json(get(ADAPTATIONS + "/candidates", "alice")).size()).isZero();
    }

    @Test
    void aVeganCanAdaptARecipeThatBreaksTheirDiet() throws Exception {
        saveProfile("alice", "{\"diet\":\"VEGAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");

        HttpResponse<String> listed = get(ADAPTATIONS + "/candidates", "alice");
        JsonNode candidates = json(listed);

        assertThat(listed.statusCode()).as(listed.body()).isEqualTo(200);
        assertThat(candidates.size()).as(listed.body()).isEqualTo(2);
        assertThat(candidates.toString()).contains("Jeera rice").contains("Palak paneer");
    }

    @Test
    void anAdaptationIsSavedPrivatelyWithTheChangesInOurOwnWords() throws Exception {
        alicAvoids(ghee);

        HttpResponse<String> response = adapt("alice", jeera, swap(ghee, oil));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        JsonNode card = json(response);
        assertThat(card.get("name").asText()).isEqualTo("Jeera rice (adapted)");
        assertThat(card.get("adaptedFrom").asText()).isEqualTo("Jeera rice");
        assertThat(card.get("dietTags").toString()).contains("VEGAN").contains("VEGETARIAN");
        assertThat(card.get("kcalPerServing").isNull()).isFalse();
        UUID id = UUID.fromString(card.get("id").asText());
        assertThat(count("""
                        SELECT count(*) FROM catalogue.recipe r
                        JOIN identity.user_account u ON u.id = r.owner_user_id
                        WHERE r.id = ? AND r.origin = 'AI_ADAPTED' AND r.status = 'PUBLISHED'
                          AND r.parent_recipe_id = ? AND r.family_group_id = ? AND lower(u.email) = 'alice@poshan.test'
                          AND r.import_key LIKE 'adapted:%'
                        """, id, jeera, familyA)).isEqualTo(1);
        // Same amounts, the original steps unchanged, and the swapped ingredient in place.
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT quantity_g::text FROM catalogue.recipe_ingredient WHERE recipe_id = ? AND ingredient_id = ?",
                        String.class,
                        id,
                        oil))
                .isEqualTo("15.00");
        assertThat(count(
                        "SELECT count(*) FROM catalogue.recipe_ingredient WHERE recipe_id = ? AND ingredient_id = ?",
                        id,
                        ghee))
                .isZero();
        assertThat(count("SELECT count(*) FROM catalogue.recipe_step WHERE recipe_id = ?", id))
                .isEqualTo(2);
        // The description is written by us.
        JsonNode detail = json(get("/api/v1/recipes/" + id, "alice"));
        assertThat(detail.get("description").asText())
                .isEqualTo("Adapted for you from Jeera rice. Changes: use Rapeseed oil instead of Ghee.");
        assertThat(detail.get("adaptedFrom").asText()).isEqualTo("Jeera rice");
        assertThat(detail.get("allergens").toString()).doesNotContain("MILK");
    }

    @Test
    void anIngredientCanSimplyBeLeftOut() throws Exception {
        alicAvoids(ghee);

        HttpResponse<String> response = adapt("alice", jeera, swap(ghee, null));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        UUID id = UUID.fromString(json(response).get("id").asText());
        assertThat(count("SELECT count(*) FROM catalogue.recipe_ingredient WHERE recipe_id = ?", id))
                .isEqualTo(2);
        assertThat(json(get("/api/v1/recipes/" + id, "alice"))
                        .get("description")
                        .asText())
                .contains("leave out Ghee");
    }

    @Test
    void changesThatBreakTheRulesAreRefusedAndNothingIsSaved() throws Exception {
        alicAvoids(ghee);
        UUID salt = ingredientId("salt");
        UUID paneer = ingredientId("paneer");
        String[][] bad = {
            // does not cover the conflicting ingredient
            {swap(salt, oil)},
            // changes it twice
            {swap(ghee, oil), swap(ghee, tofu)},
            // changes something that does not conflict as well
            {swap(ghee, oil), swap(rice, tofu)},
            // the replacement is the avoided ingredient, an unpublished ingredient, or does not exist
            {swap(ghee, ghee)},
            {swap(ghee, seitan)},
            {swap(ghee, UUID.randomUUID())},
        };
        for (String[] swaps : bad) {
            assertThat(adapt("alice", jeera, swaps).statusCode())
                    .as(String.join(",", swaps))
                    .isEqualTo(400);
        }
        assertThat(adapt("alice", jeera).statusCode()).as("no changes at all").isEqualTo(400);
        // A recipe that already fits is not adapted.
        assertThat(adapt("alice", recipeId("aloo-chana"), swap(ingredientId("onion"), tofu))
                        .statusCode())
                .isEqualTo(400);
        // A vegan may not replace with a vegetarian ingredient.
        saveProfile("alice", "{\"diet\":\"VEGAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");
        assertThat(adapt("alice", jeera, swap(ghee, paneer)).statusCode()).isEqualTo(400);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE origin = 'AI_ADAPTED'"))
                .isZero();
    }

    @Test
    void aRecipeThatWouldHaveNothingLeftCannotBeAdapted() throws Exception {
        alicAvoids(ghee, rice, ingredientId("salt"));

        HttpResponse<String> response =
                adapt("alice", jeera, swap(ghee, null), swap(rice, null), swap(ingredientId("salt"), null));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Nothing would be left");
    }

    @Test
    void aCuisineOrTimeThatDoesNotFitCannotBeAdaptedAway() throws Exception {
        saveProfile(
                "alice",
                "{\"diet\":\"ANY\",\"maxCookingMinutes\":20,\"cuisines\":[],\"excludedIngredientIds\":[\"" + ghee
                        + "\"]}");

        HttpResponse<String> response = adapt("alice", jeera, swap(ghee, oil));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("cuisines or cooking time");
    }

    @Test
    void thereIsOneAdaptedVersionPerRecipe() throws Exception {
        savedAdaptation();

        HttpResponse<String> again = adapt("alice", jeera, swap(ghee, tofu));

        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE origin = 'AI_ADAPTED'"))
                .isEqualTo(1);
        assertThat(json(get(ADAPTATIONS + "/candidates", "alice")).size()).isZero();
    }

    @Test
    void anAdaptedRecipeIsSeenByItsOwnerAndByNobodyElse() throws Exception {
        UUID adapted = savedAdaptation();

        // The owner sees it everywhere it belongs.
        assertThat(get("/api/v1/recipes/" + adapted, "alice").statusCode()).isEqualTo(200);
        assertThat(names(json(get(ADAPTATIONS, "alice")))).containsExactly("Jeera rice (adapted)");
        assertThat(names(json(get(PLAN + "/candidates", "alice")))).contains("Jeera rice (adapted)");
        assertThat(set("alice", monday.plusDays(1), "LUNCH", adapted).statusCode())
                .isEqualTo(200);

        // Another person in the same family, a person in another family, someone with no family and the operator:
        // not by address, not in lists, not as a pick, not in the operator's review.
        for (String other : new String[] {"carol", "bob", "dave", "operator"}) {
            assertThat(get("/api/v1/recipes/" + adapted, other).statusCode())
                    .as(other + " by address")
                    .isEqualTo(404);
            assertThat(names(json(get("/api/v1/recipes", other))))
                    .as(other + " list")
                    .doesNotContain("Jeera rice (adapted)");
            assertThat(names(json(get("/api/v1/recipes?q=adapted", other))))
                    .as(other + " search")
                    .isEmpty();
            assertThat(get("/api/v1/operator/recipes/" + adapted, "operator").statusCode())
                    .isEqualTo(404);
        }
        assertThat(names(json(get("/api/v1/operator/recipes", "operator")))).doesNotContain("Jeera rice (adapted)");
        assertThat(names(json(get("/api/v1/operator/recipes?status=PUBLISHED", "operator"))))
                .doesNotContain("Jeera rice (adapted)");
        assertThat(setStatus("recipes", adapted, "DRAFT").statusCode()).isEqualTo(404);
        for (String member : new String[] {"carol", "bob"}) {
            assertThat(names(json(get(PLAN + "/candidates", member))))
                    .as(member)
                    .doesNotContain("Jeera rice (adapted)");
            assertThat(set(member, monday.plusDays(1), "LUNCH", adapted).statusCode())
                    .as(member)
                    .isEqualTo(404);
            assertThat(get(ADAPTATIONS, member).statusCode()).as(member).isEqualTo(200);
            assertThat(json(get(ADAPTATIONS, member)).size()).as(member).isZero();
            assertThat(call("DELETE", ADAPTATIONS + "/" + adapted, member, null).statusCode())
                    .as(member)
                    .isEqualTo(404);
        }
        for (String nobody : new String[] {"dave", "operator"}) {
            assertThat(get(ADAPTATIONS, nobody).statusCode()).as(nobody).isEqualTo(404);
        }
        assertThat(get("/api/v1/recipes/" + adapted).statusCode()).isEqualTo(401);
        assertThat(get(ADAPTATIONS).statusCode()).isEqualTo(401);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE id = ?", adapted))
                .isEqualTo(1);
    }

    @Test
    void theCataloguesOwnListsAreNotTouchedByAdaptedRecipes() throws Exception {
        savedAdaptation();

        // Cuisines come from knowledge-base recipes only, and the picker pickers are unchanged.
        assertThat(json(get("/api/v1/cuisines", "bob")).toString()).isEqualTo("[\"North Indian\"]");
        assertThat(names(json(get("/api/v1/recipes", "bob"))))
                .containsExactlyInAnyOrder("Jeera rice", "Aloo chana", "Palak paneer");
    }

    @Test
    void deletingAnAdaptedRecipeTakesItOutOfThePlansToo() throws Exception {
        UUID adapted = savedAdaptation();
        set("alice", monday.plusDays(2), "DINNER", adapted);

        HttpResponse<String> deleted = call("DELETE", ADAPTATIONS + "/" + adapted, "alice", null);

        assertThat(deleted.statusCode()).isEqualTo(204);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE id = ?", adapted))
                .isZero();
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isZero();
        assertThat(count("SELECT count(*) FROM catalogue.recipe_ingredient WHERE recipe_id = ?", adapted))
                .isZero();
        // The original is untouched and can be adapted again.
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE id = ?", jeera))
                .isEqualTo(1);
        assertThat(json(get(ADAPTATIONS + "/candidates", "alice")).size()).isEqualTo(1);
        assertThat(call("DELETE", ADAPTATIONS + "/" + adapted, "alice", null).statusCode())
                .isEqualTo(404);
    }

    @Test
    void anotherPersonsPlanKeepsItsEntriesWhenSomeoneDeletesTheirOwnAdaptation() throws Exception {
        UUID adapted = savedAdaptation();
        set("carol", monday.plusDays(1), "LUNCH", jeera);

        call("DELETE", ADAPTATIONS + "/" + adapted, "alice", null);

        assertThat(day(week("carol", monday), monday.plusDays(1)).get("entries").size())
                .isEqualTo(1);
    }

    @Test
    void savingAndDeletingAreAuditedWithoutTheIngredientsAndNeverLogged(CapturedOutput output) throws Exception {
        UUID adapted = savedAdaptation();
        call("DELETE", ADAPTATIONS + "/" + adapted, "alice", null);

        String metadata = jdbcTemplate.queryForObject(
                "SELECT string_agg(metadata::text, ' ') FROM audit.audit_event"
                        + " WHERE action IN ('RECIPE_ADAPTED', 'ADAPTED_RECIPE_DELETED') AND family_group_id = ?",
                String.class,
                familyA);
        assertThat(metadata).isEqualTo("{} {}");
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'RECIPE_ADAPTED' AND family_group_id = ?",
                        familyA))
                .isEqualTo(1);
        assertThat(output.getAll())
                .contains("An adapted recipe was saved")
                .doesNotContain("Ghee")
                .doesNotContain("Rapeseed");
    }

    @Test
    void theDatabaseItselfRefusesAHalfOwnedRecipe() throws Exception {
        UUID aliceId =
                UUID.fromString(json(get("/api/v1/me", "alice")).get("userId").asText());
        String insert =
                "INSERT INTO catalogue.recipe (id, import_key, name, cuisine, prep_minutes, cook_minutes, difficulty,"
                        + " servings, status, origin, owner_user_id, created_at, updated_at) VALUES (?, ?, 'x', 'x', 1, 1, 'EASY', 1,"
                        + " 'DRAFT', ?, ?, now(), now())";

        for (Object[] args : new Object[][] {
            {UUID.randomUUID(), "k1", "KNOWLEDGE_BASE", aliceId}, // a catalogue recipe with an owner
            {UUID.randomUUID(), "k2", "AI_ADAPTED", aliceId}, // an adapted recipe with no parent or family
            {UUID.randomUUID(), "k3", "SOMETHING_ELSE", null},
        }) {
            try {
                jdbcTemplate.update(insert, args);
                throw new AssertionError("The database accepted " + args[2]);
            } catch (DataAccessException expected) {
                // refused, as it must be
            }
        }
    }

    @Test
    void withoutAFamilyAdaptingIsNotPossible() throws Exception {
        assertThat(adapt("dave", jeera, swap(ghee, oil)).statusCode()).isEqualTo(404);
        assertThat(get(ADAPTATIONS + "/candidates", "dave").statusCode()).isEqualTo(404);
    }
}
