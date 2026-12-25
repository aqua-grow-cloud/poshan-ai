package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.FulfilmentIntegrationTest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CookingAndPackingIT extends FulfilmentIntegrationTest {

    /** Meals for Monday are cooked on Sunday. */
    private LocalDate sunday;

    @BeforeEach
    void accepted() throws Exception {
        acceptedByBob();
        sunday = first.minusDays(1);
        clock.set(at(sunday, "08:00"));
    }

    private JsonNode dal() throws Exception {
        for (JsonNode batch : schedule(sunday)) {
            if (batch.get("name").asText().equals("Dal")) {
                return batch;
            }
        }
        throw new AssertionError("no dal");
    }

    @Test
    void theScheduleShowsScaledQuantitiesAndTheTimeToBeReady() throws Exception {
        assertThat(schedule(sunday)).hasSize(2);
        JsonNode batch = dal();
        // 600 g for two servings, so 300 g for this one portion, and 5 % for waste.
        assertThat(batch.at("/needs/0/grams").asInt()).isEqualTo(300);
        assertThat(batch.at("/needs/0/gramsWithWaste").asInt()).isEqualTo(315);
        assertThat(batch.get("readyBy").asText()).isEqualTo(at(first, "10:00").toString());
        JsonNode list =
                ok("GET", kitchenUrl + "/shopping-list?from=" + sunday + "&to=" + sunday.plusDays(4), "bob", null);
        assertThat(list).hasSize(2);
        assertThat(list.at("/1/grams").asInt()).isEqualTo(1_500);
    }

    @Test
    void aBoxLeavesOnlyWithEverythingRecorded() throws Exception {
        String box = kitchenUrl + "/boxes/" + boxes(sunday).at("/0/code").asText();
        String dal = kitchenUrl + "/batches/" + uuid(dal(), "id");
        assertThat(status(
                        "POST",
                        kitchenUrl + "/batches/"
                                + uuid(schedule(sunday.plusDays(1)).get(0), "id") + "/start",
                        "bob",
                        null))
                .isEqualTo(409);
        ok("POST", dal + "/start", "bob", null);
        assertThat(week("carol", first).at("/meals/0/status").asText()).isEqualTo("IN_PREPARATION");
        JsonNode raw = ok("POST", dal + "/temperatures", "bob", Map.of("coreCelsius", 60, "chilledCelsius", 4));
        assertThat(raw.get("status").asText()).isEqualTo("IN_PREPARATION");
        assertThat(raw.get("temperatureProblem").asText()).contains("75");
        String portion = boxes(sunday).at("/0/meals/0/code").asText();
        assertThat(status("POST", box + "/meals", "bob", Map.of("mealCode", portion)))
                .isEqualTo(409);
        ok("POST", dal + "/temperatures", "bob", Map.of("coreCelsius", 80, "chilledCelsius", 4));

        for (JsonNode batch : schedule(sunday)) {
            if (!batch.get("name").asText().equals("Dal")) {
                String url = kitchenUrl + "/batches/" + uuid(batch, "id");
                ok("POST", url + "/start", "bob", null);
                ok("POST", url + "/temperatures", "bob", Map.of("coreCelsius", 80, "chilledCelsius", 4));
            }
        }
        for (JsonNode meal : boxes(sunday).at("/0/meals")) {
            ok(
                    "POST",
                    box + "/meals",
                    "bob",
                    Map.of("mealCode", meal.get("code").asText()));
        }
        HttpResponse<String> incomplete = call("POST", box + "/completion", "bob", checklist());
        assertThat(incomplete.statusCode()).isEqualTo(409);
        assertThat(incomplete.body()).contains("the lot of Test lentils").contains("the lot of Test ghee");
        for (JsonNode batch : schedule(sunday)) {
            ok(
                    "POST",
                    kitchenUrl + "/batches/" + uuid(batch, "id") + "/lots",
                    "bob",
                    Map.of(
                            "ingredientId", uuid(batch.at("/needs/0"), "ingredientId"),
                            "supplier", "Farm shop",
                            "lotNo", "L-1"));
        }
        assertThat(status("POST", box + "/completion", "bob", Map.of("celsius", 9, "labelled", true, "sealed", true)))
                .isEqualTo(409);
        assertThat(ok("POST", box + "/completion", "bob", checklist())
                        .get("status")
                        .asText())
                .isEqualTo("PACKED");
        assertThat(week("carol", first).at("/meals/0/status").asText()).isEqualTo("PACKED");
        assertThat(dal().get("status").asText()).isEqualTo("PACKED");
    }

    @Test
    void theLabelNamesEverythingTheLawAsksForButNoAddress() throws Exception {
        String code = boxes(sunday).at("/0/code").asText();
        JsonNode label = ok("GET", kitchenUrl + "/boxes/" + code + "/label", "bob", null);
        assertThat(label.get("firstName").asText()).isEqualTo("Test");
        assertThat(label.toString())
                .contains(
                        "Bob Kitchen",
                        "MILK",
                        "Test ghee",
                        "Refrigerated",
                        "Five minutes",
                        sunday.plusDays(2).toString())
                .doesNotContain("Königstraße", "+49 171");
        assertThat(boxes(sunday).toString()).doesNotContain("Königstraße", "Person");
    }

    @Test
    void aPortionForSomebodyElseIsStoppedWithTheReason() throws Exception {
        customer("alice");
        UUID alice = userId("alice");
        String carols = boxes(sunday).at("/0/code").asText();
        // A second box of the same kitchen, for a customer who must not get ghee.
        ok("PUT", "/api/v1/me/dietary-profile", "alice", wishes(null, ghee));
        UUID box = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO fulfilment.box (id, code, kitchen_id, area_id, user_id, first_name, week, service_date,"
                        + " delivery_window, status) SELECT ?, 'ALICEBOX', kitchen_id, area_id, ?, 'Alice', week,"
                        + " service_date, delivery_window, 'OPEN' FROM fulfilment.box WHERE code = ?",
                box,
                alice,
                carols);
        cook(sunday);
        String gheeRice = null;
        for (JsonNode each : boxes(sunday)) {
            for (JsonNode meal : each.get("meals")) {
                gheeRice = meal.get("name").asText().equals("Ghee rice")
                        ? meal.get("code").asText()
                        : gheeRice;
            }
        }
        HttpResponse<String> wrong =
                call("POST", kitchenUrl + "/boxes/ALICEBOX/meals", "bob", Map.of("mealCode", gheeRice.toLowerCase()));
        assertThat(wrong.statusCode()).isEqualTo(409);
        assertThat(wrong.body()).contains("Test ghee").contains("must not get");
    }

    @Test
    void aStoppedMealMustComeOutOfAPackedBox() throws Exception {
        cook(sunday);
        pack(sunday);
        UUID version = jdbcTemplate.queryForObject(
                "SELECT recipe_version_id FROM ordering.customer_meal WHERE meal_id = ? LIMIT 1", UUID.class, lunch);
        permit("operator", "RECALL");
        ok(
                "POST",
                "/api/v1/operator/recipe-versions/" + version + "/safety-block",
                "operator",
                Map.of("reason", "Glass"));
        eventually(() -> boxes(sunday).at("/0/needsCheck").asBoolean());
        assertThat(boxes(sunday).at("/0/meals")).hasSize(1);
        assertThat(count("SELECT count(*) FROM fulfilment.batch WHERE meal_id = ? AND portions > 0", lunch))
                .isZero();
        String code = boxes(sunday).at("/0/code").asText();
        assertThat(ok("POST", kitchenUrl + "/boxes/" + code + "/removal-confirmed", "bob", null)
                        .get("needsCheck")
                        .asBoolean())
                .isFalse();
    }

    @Test
    void aReportedProblemHoldsOnlyItsPortionsAndFailsAtPickupTime() throws Exception {
        UUID dal = uuid(dal(), "id");
        assertThat(problem(dal, "reason=EQUIPMENT&portions=2").statusCode()).isEqualTo(400);
        assertThat(problem(dal, "reason=EQUIPMENT&portions=1").statusCode()).isEqualTo(200);
        assertThat(problem(dal, "reason=EQUIPMENT&portions=1").statusCode()).isEqualTo(409);
        assertThat(status("POST", kitchenUrl + "/batches/" + dal + "/start", "bob", null))
                .isEqualTo(409);
        JsonNode open = cases();
        assertThat(open).hasSize(1);
        assertThat(ok("GET", caseUrl(open.get(0)), "operator", null)
                        .get("photoPresent")
                        .asBoolean())
                .isTrue();
        workAt(first, "09:59");
        assertThat(meals("CANCELLED")).isZero();
        workAt(first, "10:00");
        assertThat(meals("CANCELLED")).isEqualTo(1);
        assertThat(refundedCents()).isEqualTo(900);
        // The other meal still needs a driver, which is a case of its own.
        assertThat(cases()).hasSize(1);
        assertThat(cases().at("/0/kind").asText()).isEqualTo("NO_COURIER");
    }

    @Test
    void theOperatorLetsTheKitchenGoOnOrGivesTheMealsUp() throws Exception {
        UUID dal = uuid(dal(), "id");
        problem(dal, "reason=STAFF&portions=1");
        ok("POST", caseUrl(cases().get(0)) + "/go-on", "operator", null);
        ok("POST", kitchenUrl + "/batches/" + dal + "/start", "bob", null);
        problem(dal, "reason=QUALITY&portions=1");
        JsonNode second = cases().get(0);
        assertThat(status("POST", caseUrl(second) + "/reassignment", "operator", Map.of("reason", "Somebody else")))
                .isEqualTo(409);
        ok("POST", caseUrl(second) + "/give-up", "operator", null);
        assertThat(meals("FAILED")).isEqualTo(1);
        assertThat(refundedCents()).isEqualTo(900);
        ok("POST", caseUrl(second) + "/closing", "operator", Map.of("outcome", "REFUNDED", "reason", "Food was burnt"));
        assertThat(status("POST", caseUrl(second) + "/take", "operator", null)).isEqualTo(409);
    }

    @Test
    void anApprovedSubstituteLeavesOutWhoMustNotGetIt() throws Exception {
        UUID soy = ingredient("Test soy", "VEGAN", "SOYBEANS");
        ok("PUT", "/api/v1/me/dietary-profile", "carol", wishes(null, soy));
        UUID dal = uuid(dal(), "id");
        assertThat(problem(dal, "reason=INGREDIENT&portions=1&replaceId=" + ghee + "&substituteId=" + soy)
                        .statusCode())
                .isEqualTo(409);
        assertThat(problem(dal, "reason=INGREDIENT&portions=1&replaceId=" + lentils + "&substituteId=" + soy)
                        .statusCode())
                .isEqualTo(200);
        String open = caseUrl(cases().get(0));
        JsonNode detail = ok("GET", open, "operator", null);
        assertThat(detail.at("/suggestion/addedAllergens/0").asText()).isEqualTo("SOYBEANS");
        assertThat(detail.at("/meals/0/conflict").asText()).contains("Test soy");
        ok("POST", open + "/substitute-approval", "operator", null);
        assertThat(meals("CANCELLED")).isEqualTo(1);
        assertThat(refundedCents()).isEqualTo(900);
    }

    @Test
    void anApprovedSubstituteIsOnTheLabelAndTheCustomerIsTold() throws Exception {
        UUID soy = ingredient("Test soy", "VEGAN", "SOYBEANS");
        UUID dal = uuid(dal(), "id");
        problem(dal, "reason=INGREDIENT&portions=1&replaceId=" + lentils + "&substituteId=" + soy);
        ok("POST", caseUrl(cases().get(0)) + "/substitute-approval", "operator", null);
        mailer.await(email("carol"), "A change in Dal");
        assertThat(status("POST", kitchenUrl + "/batches/" + dal + "/start", "bob", null))
                .isEqualTo(409);
        ok("POST", kitchenUrl + "/batches/" + dal + "/change-seen", "bob", null);
        ok("POST", kitchenUrl + "/batches/" + dal + "/start", "bob", null);
        String code = boxes(sunday).at("/0/code").asText();
        assertThat(ok("GET", kitchenUrl + "/boxes/" + code + "/label", "bob", null)
                        .toString())
                .contains("Test soy", "SOYBEANS");
    }
}
