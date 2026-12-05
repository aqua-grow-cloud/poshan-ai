package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class MealRecommendationIT extends PlanningIntegrationTest {

    private static final String RECOMMENDATIONS = PLAN + "/recommendations";

    private UUID jeera;
    private UUID aloo;

    @BeforeEach
    void setUp() throws Exception {
        importSample();
        publishAllIngredientsAndRecipe("jeera-rice");
        publishAllIngredientsAndRecipe("aloo-chana");
        jeera = recipeId("jeera-rice");
        aloo = recipeId("aloo-chana");
    }

    private JsonNode recommend(String user, String query) throws Exception {
        HttpResponse<String> response = get(RECOMMENDATIONS + query, user);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response);
    }

    private static List<String> names(JsonNode recommendation) {
        List<String> names = new ArrayList<>();
        recommendation
                .get("picks")
                .forEach(pick -> names.add(pick.get("recipe").get("name").asText()));
        return names;
    }

    @Test
    void picksForASlotAreTheRecipesThatFit_withFixedReasons() throws Exception {
        JsonNode lunch = recommend("alice", "?date=" + today + "&slot=LUNCH");

        assertThat(lunch.get("date").asText()).isEqualTo(today.toString());
        assertThat(lunch.get("slot").asText()).isEqualTo("LUNCH");
        assertThat(lunch.get("slotFilled").asBoolean()).isFalse();
        assertThat(names(lunch)).containsExactlyInAnyOrder("Jeera rice", "Aloo chana");
        JsonNode reasons = lunch.get("picks").get(0).get("reasons");
        assertThat(reasons.get(reasons.size() - 1).asText()).isEqualTo("Not in your recent plans");
        assertThat(lunch.get("picks").get(0).get("recipe").get("kcalPerServing").asDouble())
                .isPositive();
    }

    @Test
    void foodPreferencesAreNeverViolated() throws Exception {
        saveProfile(
                "alice",
                "{\"diet\":\"ANY\",\"cuisines\":[],\"excludedIngredientIds\":[\"" + ingredientId("ghee") + "\"]}");

        assertThat(names(recommend("alice", "?slot=DINNER"))).containsExactly("Aloo chana");

        saveProfile("alice", "{\"diet\":\"ANY\",\"maxCookingMinutes\":5,\"cuisines\":[],\"excludedIngredientIds\":[]}");

        assertThat(recommend("alice", "?slot=DINNER").get("picks").size()).isZero();
    }

    @Test
    void whatIsAlreadyPlannedComesLast_andFilledSlotsAreFlagged() throws Exception {
        set("alice", today, "DINNER", jeera);

        JsonNode lunch = recommend("alice", "?date=" + today + "&slot=LUNCH");
        JsonNode dinner = recommend("alice", "?date=" + today + "&slot=DINNER");

        assertThat(names(lunch)).containsExactly("Aloo chana", "Jeera rice");
        assertThat(lunch.get("picks").get(1).get("reasons").toString()).contains("In your recent plans");
        assertThat(lunch.get("slotFilled").asBoolean()).isFalse();
        assertThat(dinner.get("slotFilled").asBoolean()).isTrue();
    }

    @Test
    void anotherPersonsPlanChangesNothing() throws Exception {
        set("carol", today, "DINNER", jeera);
        set("bob", today, "DINNER", aloo);

        JsonNode alice = recommend("alice", "?date=" + today + "&slot=LUNCH");

        for (JsonNode pick : alice.get("picks")) {
            assertThat(pick.get("reasons").toString()).doesNotContain("In your recent plans");
        }
        assertThat(recommend("alice", "?date=" + today + "&slot=LUNCH")).isEqualTo(alice);
    }

    @Test
    void withoutASlotItIsTheNextOneThatIsStillFree() throws Exception {
        JsonNode next = recommend("alice", "?date=" + today);

        assertThat(next.get("date").asText()).isEqualTo(today.toString());
        assertThat(List.of("BREAKFAST", "LUNCH", "SNACK", "DINNER"))
                .contains(next.get("slot").asText());
        // Fill every slot and it falls back to the slot the clock points at, flagged as filled.
        for (String slot : List.of("BREAKFAST", "LUNCH", "DINNER")) {
            set("alice", today, slot, jeera);
        }
        assertThat(recommend("alice", "?date=" + today + "&slot=BREAKFAST")
                        .get("slotFilled")
                        .asBoolean())
                .isTrue();
    }

    @Test
    void daysThatCannotBePlannedAndBadValuesAreRefused() throws Exception {
        assertThat(get(RECOMMENDATIONS + "?date=" + monday.minusWeeks(1) + "&slot=LUNCH", "alice")
                        .statusCode())
                .isEqualTo(400);
        assertThat(get(RECOMMENDATIONS + "?date=" + monday.plusWeeks(13) + "&slot=LUNCH", "alice")
                        .statusCode())
                .isEqualTo(400);
        assertThat(get(RECOMMENDATIONS + "?slot=BRUNCH", "alice").statusCode()).isEqualTo(400);
        assertThat(get(RECOMMENDATIONS + "?date=tomorrow", "alice").statusCode())
                .isEqualTo(400);
    }

    @Test
    void aPersonWithoutAFamilyOrATokenGetsNothing() throws Exception {
        for (String user : new String[] {"dave", "operator"}) {
            assertThat(get(RECOMMENDATIONS, user).statusCode()).as(user).isEqualTo(404);
        }
        assertThat(get(RECOMMENDATIONS).statusCode()).isEqualTo(401);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan")).isZero();
    }
}
