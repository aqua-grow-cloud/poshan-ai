package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.catalogue.CatalogueIntegrationTest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class MealPlanIT extends CatalogueIntegrationTest {

    private static final String PLAN = "/api/v1/me/meal-plan";

    private final LocalDate monday =
            LocalDate.now(ZoneId.of("Europe/Berlin")).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

    private UUID jeera;
    private UUID aloo;
    private UUID familyA;
    private UUID familyB;

    @BeforeEach
    void setUp() throws Exception {
        jdbcTemplate.update("DELETE FROM family.family_invitation");
        jdbcTemplate.update("DELETE FROM family.family_membership");
        jdbcTemplate.update("DELETE FROM family.family_group");
        importSample();
        publishAllIngredientsAndRecipe("jeera-rice");
        publishAllIngredientsAndRecipe("aloo-chana");
        jeera = recipeId("jeera-rice");
        aloo = recipeId("aloo-chana");
        familyA = createFamily("Family A");
        familyB = createFamily("Family B");
        putInFamily(familyA, "alice");
        putInFamily(familyA, "carol");
        putInFamily(familyB, "bob");
    }

    private UUID createFamily(String name) throws Exception {
        HttpResponse<String> response =
                call("POST", "/api/v1/operator/families", "operator", "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }

    private void putInFamily(UUID familyId, String user) throws Exception {
        UUID userId =
                UUID.fromString(json(get("/api/v1/me", user)).get("userId").asText());
        jdbcTemplate.update(
                "INSERT INTO family.family_membership (id, family_group_id, user_id, role, status, joined_at, updated_at)"
                        + " VALUES (?, ?, ?, 'FAMILY_MEMBER', 'ACTIVE', ?, ?)",
                UUID.randomUUID(),
                familyId,
                userId,
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()));
    }

    private HttpResponse<String> set(String user, LocalDate date, String slot, UUID recipe) throws Exception {
        return call(
                "PUT",
                PLAN + "/entries",
                user,
                "{\"date\":\"" + date + "\",\"slot\":\"" + slot + "\",\"recipeId\":\"" + recipe + "\"}");
    }

    private JsonNode week(String user, LocalDate anyDay) throws Exception {
        HttpResponse<String> response = get(PLAN + "?week=" + anyDay, user);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response);
    }

    private JsonNode day(JsonNode week, LocalDate date) {
        for (JsonNode day : week.get("days")) {
            if (day.get("date").asText().equals(date.toString())) {
                return day;
            }
        }
        throw new AssertionError("No such day " + date);
    }

    private void saveProfile(String user, String json) throws Exception {
        assertThat(call("PUT", "/api/v1/me/profile", user, json).statusCode()).isEqualTo(200);
    }

    @Test
    void anEmptyWeekHasSevenEmptyDaysAndCanBeEdited() throws Exception {
        JsonNode week = json(get(PLAN, "alice"));

        assertThat(week.get("weekStart").asText()).isEqualTo(monday.toString());
        assertThat(week.get("editable").asBoolean()).isTrue();
        assertThat(week.get("days").size()).isEqualTo(7);
        for (JsonNode day : week.get("days")) {
            assertThat(day.get("entries").size()).isZero();
            assertThat(day.get("nutrition").isNull()).isTrue();
        }
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan")).isZero();
    }

    @Test
    void aRecipeIsPlacedInASlotAndTheDayShowsOneServingOfEach() throws Exception {
        LocalDate wednesday = monday.plusDays(2);

        HttpResponse<String> lunch = set("alice", wednesday, "LUNCH", jeera);
        HttpResponse<String> dinner = set("alice", wednesday, "DINNER", aloo);

        assertThat(lunch.statusCode()).as(lunch.body()).isEqualTo(200);
        assertThat(dinner.statusCode()).isEqualTo(200);
        JsonNode planned = day(week("alice", wednesday), wednesday);
        assertThat(planned.get("entries").size()).isEqualTo(2);
        assertThat(planned.get("entries").get(0).get("slot").asText()).isEqualTo("LUNCH");
        assertThat(planned.get("entries").get(0).get("recipe").get("name").asText())
                .isEqualTo("Jeera rice");
        assertThat(planned.get("entries").get(1).get("slot").asText()).isEqualTo("DINNER");
        // The day adds one serving of each; calories are calculated from the macros of both.
        double lunchKcal = planned.get("entries")
                .get(0)
                .get("recipe")
                .get("kcalPerServing")
                .asDouble();
        double dinnerKcal = planned.get("entries")
                .get(1)
                .get("recipe")
                .get("kcalPerServing")
                .asDouble();
        assertThat(planned.get("nutrition").get("total").get("kcal").asDouble())
                .isCloseTo(lunchKcal + dinnerKcal, org.assertj.core.data.Offset.offset(0.15));
    }

    @Test
    void placingAnotherRecipeInTheSameSlotReplacesIt_andRemovingEmptiesIt() throws Exception {
        LocalDate tuesday = monday.plusDays(1);
        set("alice", tuesday, "LUNCH", jeera);

        set("alice", tuesday, "LUNCH", aloo);

        JsonNode replaced = day(week("alice", tuesday), tuesday);
        assertThat(replaced.get("entries").size()).isEqualTo(1);
        assertThat(replaced.get("entries").get(0).get("recipe").get("name").asText())
                .isEqualTo("Aloo chana");
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isEqualTo(1);

        HttpResponse<String> removed = call("DELETE", PLAN + "/entries?date=" + tuesday + "&slot=LUNCH", "alice", null);
        HttpResponse<String> removedAgain =
                call("DELETE", PLAN + "/entries?date=" + tuesday + "&slot=LUNCH", "alice", null);

        assertThat(removed.statusCode()).isEqualTo(200);
        assertThat(removedAgain.statusCode()).isEqualTo(200);
        assertThat(day(json(removed), tuesday).get("entries").size()).isZero();
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isZero();
    }

    @Test
    void thePlanFollowsThePersonsFoodPreferences() throws Exception {
        LocalDate day = monday.plusDays(3);

        saveProfile("alice", "{\"diet\":\"VEGAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");
        HttpResponse<String> notVegan = set("alice", day, "LUNCH", jeera);
        saveProfile(
                "alice", "{\"diet\":\"ANY\",\"maxCookingMinutes\":20,\"cuisines\":[],\"excludedIngredientIds\":[]}");
        HttpResponse<String> tooSlow = set("alice", day, "LUNCH", jeera);
        saveProfile(
                "alice",
                "{\"diet\":\"ANY\",\"cuisines\":[],\"excludedIngredientIds\":[\"" + ingredientId("ghee") + "\"]}");
        HttpResponse<String> hasExcluded = set("alice", day, "LUNCH", jeera);
        HttpResponse<String> fine = set("alice", day, "LUNCH", aloo);

        for (HttpResponse<String> refused : java.util.List.of(notVegan, tooSlow, hasExcluded)) {
            assertThat(refused.statusCode()).isEqualTo(400);
            assertThat(refused.body()).contains("does not fit your food preferences");
        }
        assertThat(fine.statusCode()).isEqualTo(200);
        // What may be picked is the same list the preferences produce.
        JsonNode candidates = json(get(PLAN + "/candidates", "alice"));
        assertThat(candidates.size()).isEqualTo(1);
        assertThat(candidates.get(0).get("name").asText()).isEqualTo("Aloo chana");
    }

    @Test
    void onlyPublishedRecipesCanBePlanned() throws Exception {
        UUID draft = recipeId("sambar");

        assertThat(set("alice", monday, "LUNCH", draft).statusCode()).isEqualTo(404);
        assertThat(set("alice", monday, "LUNCH", UUID.randomUUID()).statusCode())
                .isEqualTo(404);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isZero();
    }

    @Test
    void weeksThatAreOverOrFarAheadCannotBeChanged_butPastWeeksCanBeSeen() throws Exception {
        LocalDate lastWeek = monday.minusDays(3);
        LocalDate farAhead = monday.plusWeeks(13);

        assertThat(set("alice", lastWeek, "LUNCH", jeera).statusCode()).isEqualTo(400);
        assertThat(set("alice", farAhead, "LUNCH", jeera).statusCode()).isEqualTo(400);
        assertThat(set("alice", monday.plusWeeks(12), "LUNCH", jeera).statusCode())
                .isEqualTo(200);
        assertThat(week("alice", lastWeek).get("editable").asBoolean()).isFalse();
        assertThat(call("DELETE", PLAN + "/entries?date=" + lastWeek + "&slot=LUNCH", "alice", null)
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void badRequestsAreRefused() throws Exception {
        assertThat(call("PUT", PLAN + "/entries", "alice", "{\"slot\":\"LUNCH\",\"recipeId\":\"" + jeera + "\"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(call(
                                "PUT",
                                PLAN + "/entries",
                                "alice",
                                "{\"date\":\"" + monday + "\",\"slot\":\"BRUNCH\",\"recipeId\":\"" + jeera + "\"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(call(
                                "PUT",
                                PLAN + "/entries",
                                "alice",
                                "{\"date\":\"tomorrow\",\"slot\":\"LUNCH\",\"recipeId\":\"" + jeera + "\"}")
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void aPlanIsPrivateToItsOwner_evenInTheSameFamily() throws Exception {
        set("alice", monday.plusDays(1), "LUNCH", jeera);

        // Carol is in alice's family and bob is in another; neither sees it, and the operator has no plan of their own.
        for (String user : new String[] {"carol", "bob"}) {
            JsonNode other = week(user, monday);
            for (JsonNode day : other.get("days")) {
                assertThat(day.get("entries").size()).as(user).isZero();
            }
        }
        // Their own edits do not touch alice's plan.
        set("carol", monday.plusDays(1), "LUNCH", aloo);
        set("bob", monday.plusDays(1), "LUNCH", aloo);
        JsonNode alicesDay = day(week("alice", monday), monday.plusDays(1));
        assertThat(alicesDay.get("entries").size()).isEqualTo(1);
        assertThat(alicesDay.get("entries").get(0).get("recipe").get("name").asText())
                .isEqualTo("Jeera rice");
        // Each plan carries the family of its owner.
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan WHERE family_group_id = ?", familyA))
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan WHERE family_group_id = ?", familyB))
                .isEqualTo(1);
    }

    @Test
    void aPersonWithoutAFamilyOrWithoutATokenGetsNothing() throws Exception {
        for (String user : new String[] {"dave", "operator"}) {
            assertThat(get(PLAN, user).statusCode()).as(user).isEqualTo(404);
            assertThat(get(PLAN + "/candidates", user).statusCode()).as(user).isEqualTo(404);
            assertThat(set(user, monday, "LUNCH", jeera).statusCode()).as(user).isEqualTo(404);
        }
        assertThat(get(PLAN).statusCode()).isEqualTo(401);
        assertThat(get(PLAN + "/candidates").statusCode()).isEqualTo(401);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan")).isZero();
    }

    @Test
    void aMemberWhoLeavesTheFamilyLosesAccessToThePlan() throws Exception {
        set("alice", monday, "LUNCH", jeera);
        jdbcTemplate.update(
                "UPDATE family.family_membership SET status = 'REMOVED' WHERE user_id = (SELECT id FROM identity.user_account WHERE lower(email) = 'alice@poshan.test')");

        assertThat(get(PLAN, "alice").statusCode()).isEqualTo(404);
        assertThat(set("alice", monday, "DINNER", aloo).statusCode()).isEqualTo(404);
    }

    @Test
    void aRecipeThatIsWithdrawnShowsAsUnavailableAndTheDayHasNoNutrition() throws Exception {
        LocalDate day = monday.plusDays(4);
        set("alice", day, "LUNCH", jeera);
        set("alice", day, "DINNER", aloo);

        setStatus("recipes", jeera, "DRAFT");

        JsonNode shown = day(week("alice", day), day);
        assertThat(shown.get("entries").get(0).get("available").asBoolean()).isFalse();
        assertThat(shown.get("entries").get(0).get("recipe").isNull()).isTrue();
        assertThat(shown.get("entries").get(1).get("available").asBoolean()).isTrue();
        assertThat(shown.get("nutrition").isNull()).isTrue();
    }

    @Test
    void aChangeIsAuditedWithTheSlotButNeverTheRecipe(CapturedOutput output) throws Exception {
        int before = count("SELECT count(*) FROM audit.audit_event WHERE action = 'PLAN_EDITED'");
        LocalDate day = monday.plusDays(1);

        set("alice", day, "LUNCH", jeera);
        call("DELETE", PLAN + "/entries?date=" + day + "&slot=LUNCH", "alice", null);

        assertThat(count("SELECT count(*) FROM audit.audit_event WHERE action = 'PLAN_EDITED'"))
                .isEqualTo(before + 2);
        String metadata = jdbcTemplate.queryForObject(
                "SELECT string_agg(metadata::text, ' ') FROM audit.audit_event WHERE action = 'PLAN_EDITED'",
                String.class);
        assertThat(metadata).contains("\"change\"").contains("LUNCH").contains(day.toString());
        assertThat(metadata).doesNotContain("Jeera").doesNotContain(jeera.toString());
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'PLAN_EDITED' AND family_group_id = ?",
                        familyA))
                .isEqualTo(2);
        assertThat(output.getAll()).contains("A meal plan was changed").doesNotContain("Jeera rice");
    }
}
