package com.poshanai.offering;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class PlanAndMenuIT extends CommercialIntegrationTest {

    private static final String MEALS = "/api/v1/menu/meals";

    private UUID nutritionist;
    private UUID kitchen;
    private UUID lentils;
    private UUID ghee;
    private UUID chicken;

    @BeforeEach
    void partners() throws Exception {
        openAnyway(area("Stuttgart", "70173"));
        nutritionist = approvedOrganisation("alice", "NUTRITIONIST", "Alice Nutrition");
        kitchen = approvedKitchen("bob", organisation("bob", "KITCHEN", "Bob Kitchens"), "Bob Kitchen", "70173");
        lentils = ingredient("Test lentils", "VEGAN");
        ghee = ingredient("Test ghee", "VEGETARIAN", "MILK");
        chicken = ingredient("Test chicken", "ANIMAL");
    }

    private UUID meal(String name, String category, int price, UUID... of) throws Exception {
        return meal("alice", nutritionist, name, category, price, kitchen, of);
    }

    private JsonNode menu(String query) throws Exception {
        HttpResponse<String> response = get(MEALS + "?market=DE" + query.replace('?', '&'));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response);
    }

    private JsonNode publishedPlan(String name, Map<String, UUID> meals) throws Exception {
        JsonNode plan = plan("alice", nutritionist, planBody(name, meals));
        release("alice", "PLAN", uuid(plan, "id"), monday(2));
        return plan;
    }

    @Test
    void visitorsSeeAndFilterOnlyWhatIsSold() throws Exception {
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        meal("Ghee rice", "DINNER", 1000, ghee);
        recipe("alice", nutritionist, recipeBody("Unpublished", "LUNCH", lentils));

        assertThat(menu("").get("meals")).hasSize(2);
        assertThat(menu("?diet=VEGAN").get("meals")).hasSize(1);
        assertThat(menu("?without=MILK").at("/meals/0/mealId").asText()).isEqualTo(dal.toString());
        assertThat(menu("?category=DINNER&without=MILK").get("meals")).isEmpty();
        assertThat(menu("?maxKcal=100").get("removedMost").asText()).isEqualTo("maxKcal");
        assertThat(get(MEALS + "/" + UUID.randomUUID()).statusCode()).isEqualTo(404);

        ok("POST", "/api/v1/operator/meals/" + dal + "/activation", "operator", Map.of("active", false));
        assertThat(menu("").get("meals")).hasSize(1);
    }

    @Test
    void theOwnDietAndExclusionsAlwaysApply() throws Exception {
        meal("Dal", "LUNCH", 900, lentils);
        meal("Ghee rice", "DINNER", 1000, ghee);
        meal("Chicken", "DINNER", 1200, chicken);
        String profile = "/api/v1/me/dietary-profile";
        ok("PUT", profile, "carol", profile("VEGETARIAN"));
        assertThat(ok("GET", MEALS + "?market=DE", "carol", null).get("meals")).hasSize(2);
        ok("PUT", profile, "carol", profile("VEGETARIAN", ghee));
        assertThat(ok("GET", MEALS + "?market=DE", "carol", null)
                        .at("/meals/0/name")
                        .asText())
                .isEqualTo("Dal");
        // Nobody else's view changes.
        assertThat(ok("GET", MEALS + "?market=DE", "dave", null).get("meals")).hasSize(3);
    }

    private static Map<String, Object> profile(String diet, UUID... excluded) {
        return Map.of(
                "diet", diet,
                "excludedIngredientIds", List.of(excluded),
                "cuisines", List.of("South Indian"),
                "goals", List.of("HIGH_PROTEIN"));
    }

    @Test
    void aProfileNeverHoldsAnAllergyAndIsPrivate() throws Exception {
        ok("PUT", "/api/v1/me/dietary-profile", "carol", profile("VEGAN", lentils));
        JsonNode mine = ok("GET", "/api/v1/me/dietary-profile", "carol", null);
        assertThat(mine.get("noAllergyConfirmed").asBoolean()).isFalse();
        assertThat(ok("GET", "/api/v1/me/dietary-profile", "dave", null).get("excludedIngredients"))
                .isEmpty();
        assertThat(status("PUT", "/api/v1/me/dietary-profile", "carol", profile("VEGAN", UUID.randomUUID())))
                .isEqualTo(400);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT column_name FROM information_schema.columns WHERE table_schema = 'customer'",
                        String.class))
                .noneMatch(column -> column.contains("allerg"));
        // What was chosen does not go to the audit log.
        assertThat(jdbcTemplate.queryForList(
                        "SELECT metadata::text FROM audit.audit_event WHERE action = 'DIETARY_PROFILE_SAVED'",
                        String.class))
                .containsOnly("{}");
    }

    @Test
    void onlyThePlatformSetsPricesAndOnlySellableMealsGoLive() throws Exception {
        JsonNode version = publishedRecipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils));
        Map<String, Object> create =
                Map.of("recipeId", uuid(version, "recipeId"), "market", "DE", "meal", mealBody("LUNCH", 900, kitchen));
        assertThat(status("POST", "/api/v1/operator/meals", "alice", create)).isEqualTo(403);
        String ready = "/api/v1/operator/meals/recipes";
        assertThat(status("GET", ready, "alice", null)).isEqualTo(403);
        permit("operator", "OPERATIONS");
        assertThat(ok("GET", ready, "operator", null).toString()).contains("\"name\":\"Dal\"");
        UUID meal = uuid(ok("POST", "/api/v1/operator/meals", "operator", create), "mealId");
        // Still possible in the other market.
        assertThat(ok("GET", ready, "operator", null).at("/0/markets").toString())
                .isEqualTo("[\"IN\"]");
        assertThat(menu("").get("meals")).isEmpty();

        Map<String, Object> tooLong = mealBody("LUNCH", 900, kitchen);
        tooLong.put("useByDays", 10);
        ok("PUT", "/api/v1/operator/meals/" + meal, "operator", tooLong);
        String activation = "/api/v1/operator/meals/" + meal + "/activation";
        assertThat(status("POST", activation, "operator", Map.of("active", true)))
                .isEqualTo(409);
        ok("PUT", "/api/v1/operator/meals/" + meal, "operator", mealBody("LUNCH", 950, kitchen));
        ok("POST", activation, "operator", Map.of("active", true));
        assertThat(menu("").at("/meals/0/priceCents").asInt()).isEqualTo(950);
        assertThat(audited("MEAL_CHANGED", meal)).isEqualTo(3);
    }

    @Test
    void aPlanNeedsAMealInEveryCellThatFitsItsDiet() throws Exception {
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        UUID chickenMeal = meal("Chicken", "LUNCH", 900, chicken);
        String plans = "/api/v1/organisations/" + nutritionist + "/plans";

        Map<String, Object> vegan = planBody("Vegan week", Map.of("LUNCH", chickenMeal));
        vegan.put("diet", "VEGAN");
        HttpResponse<String> refused = call("POST", plans, "alice", vegan);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("Test chicken");
        assertThat(status("POST", plans, "alice", planBody("Wrong", Map.of("DINNER", dal))))
                .isEqualTo(409);

        Map<String, Object> incomplete = planBody("Gaps", Map.of("LUNCH", dal));
        incomplete.put("slots", ((List<?>) incomplete.get("slots")).subList(0, 6));
        JsonNode gaps = plan("alice", nutritionist, incomplete);
        assertThat(gaps.get("problems")).hasSize(1);
        assertThat(status("POST", "/api/v1/content/PLAN/" + uuid(gaps, "id") + "/submission", "alice", null))
                .isEqualTo(409);
        assertThat(status("GET", "/api/v1/plan-versions/" + uuid(gaps, "id"), "bob", null))
                .isEqualTo(404);
    }

    @Test
    void aPublishedPlanIsFoundWhereItCanBeCooked() throws Exception {
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        UUID planId = uuid(publishedPlan("Lentil week", Map.of("LUNCH", dal)), "planId");
        String plans = "/api/v1/menu/plans";
        JsonNode found = json(get(plans + "?market=DE&postcode=70173"));
        assertThat(found.at("/0/planId").asText()).isEqualTo(planId.toString());
        assertThat(found.at("/0/weeklyPriceCents").asInt()).isEqualTo(6300);
        assertThat(found.at("/0/nutritionist/title").asText()).isEqualTo("Dietitian");
        assertThat(found.at("/0/dailyNutrition/0/total/kcal").asDouble()).isEqualTo(294.0);
        assertThat(json(get(plans + "?market=DE&postcode=10115"))).isEmpty();

        jdbcTemplate.update("DELETE FROM offering.meal_kitchen");
        assertThat(json(get(plans + "?market=DE&postcode=70173"))).isEmpty();
    }

    @Test
    void publishingStartsOnAMondayThatIsStillOpen() throws Exception {
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        UUID id = uuid(plan("alice", nutritionist, planBody("Week", Map.of("LUNCH", dal))), "id");
        permit("dave", "CONTENT_REVIEW");
        ok("POST", "/api/v1/content/PLAN/" + id + "/submission", "alice", null);
        ok(
                "POST",
                "/api/v1/operator/content/PLAN/" + id + "/review",
                "dave",
                Map.of("checklist", passed(), "approve", true));
        String publication = "/api/v1/content/PLAN/" + id + "/publication";
        assertThat(status("POST", publication, "alice", Map.of())).isEqualTo(400);
        assertThat(status(
                        "POST",
                        publication,
                        "alice",
                        Map.of("firstWeek", monday(2).plusDays(1).toString())))
                .isEqualTo(400);
        assertThat(status(
                        "POST",
                        publication,
                        "alice",
                        Map.of("firstWeek", monday(0).toString())))
                .isEqualTo(409);
        ok("POST", publication, "alice", Map.of("firstWeek", monday(2).toString()));
    }

    @Test
    void retiringNeedsTwoWeeksNoticeAndTheOwner() throws Exception {
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        UUID planId = uuid(publishedPlan("Week", Map.of("LUNCH", dal)), "planId");
        String retirement = "/api/v1/plans/" + planId + "/retirement";
        assertThat(status("POST", retirement, "alice", Map.of("from", monday(1).toString())))
                .isEqualTo(400);
        assertThat(status("POST", retirement, "bob", Map.of("from", monday(4).toString())))
                .isEqualTo(404);
        ok("POST", retirement, "alice", Map.of("from", monday(4).toString()));
        assertThat(audited("PLAN_RETIRED", planId)).isEqualTo(1);
    }

    @Test
    void anotherNutritionistUsesAMealOnlyWhenItIsShared() throws Exception {
        UUID other = approvedOrganisation("dave", "NUTRITIONIST", "Dave Nutrition");
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        String plans = "/api/v1/organisations/" + other + "/plans";
        assertThat(ok("GET", plans + "/meals", "dave", null)).isEmpty();
        assertThat(status("POST", plans, "dave", planBody("Borrowed", Map.of("LUNCH", dal))))
                .isEqualTo(400);
        jdbcTemplate.update("UPDATE offering.recipe SET shared = TRUE");
        assertThat(ok("GET", plans + "/meals", "dave", null)).hasSize(1);
        ok("POST", plans, "dave", planBody("Borrowed", Map.of("LUNCH", dal)));
    }

    @Test
    void aBlockedRecipeLeavesTheMenuAtOnce() throws Exception {
        UUID dal = meal("Dal", "LUNCH", 900, lentils);
        publishedPlan("Week", Map.of("LUNCH", dal));
        UUID version = jdbcTemplate.queryForObject("SELECT id FROM offering.recipe_version", UUID.class);
        assertThat(ok("GET", "/api/v1/recipe-versions/" + version + "/impact", "alice", null)
                        .at("/plans/0")
                        .asText())
                .isEqualTo("Week");
        permit("dave", "RECALL");
        ok("POST", "/api/v1/operator/recipe-versions/" + version + "/safety-block", "dave", Map.of("reason", "Glass"));
        assertThat(menu("").get("meals")).isEmpty();
        assertThat(json(get("/api/v1/menu/plans?market=DE"))).isEmpty();
    }
}
