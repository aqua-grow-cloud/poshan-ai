package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.FulfilmentIntegrationTest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class KitchenAnswerIT extends FulfilmentIntegrationTest {

    private UUID other;
    private UUID daveOrganisation;

    @BeforeEach
    void anotherKitchen() throws Exception {
        daveOrganisation = organisation("dave", "KITCHEN", "Dave Kitchens");
        other = approvedKitchen("dave", daveOrganisation, "Dave Kitchen", "70173");
        payRate(daveOrganisation, "PORTION_COOKED", 450);
        for (UUID meal : List.of(lunch, dinner)) {
            jdbcTemplate.update("INSERT INTO offering.meal_kitchen (meal_id, kitchen_id) VALUES (?, ?)", meal, other);
        }
    }

    private void askBobThenOpenDave() throws Exception {
        allocate();
        confirmAllocation();
        kitchenCanCook("dave", other, 100, "VEGAN", "VEGETARIAN");
    }

    private String batch(int index) throws Exception {
        return kitchenUrl + "/batches/" + uuid(proposals("bob", kitchen).get(index), "id");
    }

    @Test
    void aRejectedMealGoesToTheNextKitchenAndTheHistoryStays() throws Exception {
        askBobThenOpenDave();
        String rejected = batch(0);
        assertThat(status("POST", rejected + "/rejection", "bob", Map.of())).isEqualTo(400);
        ok("POST", rejected + "/rejection", "bob", Map.of("reason", "Oven is broken"));
        assertThat(status("POST", rejected + "/acceptance", "bob", Map.of())).isEqualTo(409);
        fulfilmentCycle.run();
        // Sent on at once, without waiting for the operator, and not to the same kitchen again.
        assertThat(proposals("dave", other)).hasSize(1);
        acceptAll("dave", other);
        assertThat(allocation().toString())
                .contains("REJECTED")
                .contains("Oven is broken")
                .contains("Dave Kitchen");
        assertThat(week("carol", first).get("meals").toString()).contains("Dave Kitchen");
    }

    @Test
    void aPartIsAcceptedAndTheRestLooksForAnotherKitchen() throws Exception {
        customer("alice");
        // Alice joins the same week, so that there are two portions of every meal.
        clock.set(at(first.minusDays(4), "11:00"));
        subscribe("alice", "card");
        goTo(first.minusDays(4), "12:00");
        askBobThenOpenDave();
        String url = batch(0);
        assertThat(status("POST", url + "/acceptance", "bob", Map.of("portions", 3)))
                .isEqualTo(400);
        JsonNode accepted = ok("POST", url + "/acceptance", "bob", Map.of("portions", 1));
        assertThat(accepted.get("portions").asInt()).isEqualTo(1);
        assertThat(allocation().get("openPortions").asInt()).isEqualTo(1);
        fulfilmentCycle.run();
        assertThat(proposals("dave", other)).hasSize(1);
        assertThat(proposals("dave", other).at("/0/portions").asInt()).isEqualTo(1);
    }

    @Test
    void noAnswerIsANo() throws Exception {
        askBobThenOpenDave();
        String url = batch(0);
        clock.set(at(first.minusDays(3), "12:00"));
        HttpResponse<String> late = call("POST", url + "/acceptance", "bob", Map.of());
        assertThat(late.statusCode()).isEqualTo(409);
        assertThat(late.body()).contains("EXPIRED");
        fulfilmentCycle.run();
        assertThat(proposals("bob", kitchen)).isEmpty();
        JsonNode next = proposals("dave", other);
        assertThat(next).hasSize(10);
        assertThat(next.at("/0/respondBy").asText())
                .isEqualTo(at(first.minusDays(3), "16:00").toString());
    }

    @Test
    void nobodyReachesAnotherKitchensWork() throws Exception {
        askBobThenOpenDave();
        String url = batch(0);
        assertThat(status("POST", url + "/acceptance", "dave", Map.of())).isEqualTo(404);
        assertThat(status("POST", url.replace(kitchen.toString(), other.toString()) + "/acceptance", "dave", Map.of()))
                .isEqualTo(404);
        assertThat(status("GET", kitchenUrl + "/proposals", "dave", null)).isEqualTo(404);
        assertThat(status("GET", kitchenUrl + "/setup", "dave", null)).isEqualTo(404);
        assertThat(status("PUT", kitchenUrl + "/setup", "dave", kitchenSetup(1)))
                .isEqualTo(404);
        assertThat(status("GET", kitchenUrl + "/schedule?from=" + first + "&to=" + first, "dave", null))
                .isEqualTo(404);
        assertThat(status("GET", kitchenUrl + "/boxes?productionDate=" + first, "dave", null))
                .isEqualTo(404);
        assertThat(status("GET", allocationUrl(), "bob", null)).isEqualTo(403);
        assertThat(status("GET", "/api/v1/operator/cases", "bob", null)).isEqualTo(403);
        assertThat(status("GET", "/api/v1/organisations/" + kitchenOrganisation + "/rates", "dave", null))
                .isEqualTo(404);
        assertThat(status(
                        "POST",
                        "/api/v1/operator/organisations/" + kitchenOrganisation + "/rates",
                        "bob",
                        Map.of("kind", "PORTION_COOKED", "amountCents", 9999, "validFrom", "2026-01-01")))
                .isEqualTo(403);
    }

    @Test
    void capacityCannotDropBelowWhatWasAccepted() throws Exception {
        acceptedByBob();
        HttpResponse<String> less = call("PUT", kitchenUrl + "/setup", "bob", kitchenSetup(1, "VEGAN", "VEGETARIAN"));
        assertThat(less.statusCode()).isEqualTo(409);
        assertThat(less.body()).contains("already accepted 2 portions");
        Map<String, Object> closed = kitchenSetup(100, "VEGAN", "VEGETARIAN");
        closed.put("days", List.of(Map.of("day", first.minusDays(1).toString(), "portions", 0)));
        assertThat(status("PUT", kitchenUrl + "/setup", "bob", closed)).isEqualTo(409);
        closed.put("days", List.of(Map.of("day", first.plusDays(5).toString(), "portions", 0)));
        ok("PUT", kitchenUrl + "/setup", "bob", closed);
    }

    @Test
    void aSuspendedKitchenLosesItsWorkToTheQueueAtOnce() throws Exception {
        askBobThenOpenDave();
        acceptAll("bob", kitchen);
        UUID verification = verificationOf("bob", kitchenOrganisation, kitchen);
        assertThat(decide("operator", verification, "SUSPENDED").statusCode()).isEqualTo(200);
        eventually(() -> meals("ACCEPTED") == 0);
        JsonNode open = cases();
        assertThat(open).hasSize(1);
        assertThat(open.at("/0/kind").asText()).isEqualTo("KITCHEN_NOT_ALLOWED");
        assertThat(open.at("/0/unsettledMeals").asInt()).isEqualTo(10);
        mailer.await(email("operator"), "Critical");
        fulfilmentCycle.run();
        assertThat(proposals("dave", other)).hasSize(10);
        acceptAll("dave", other);
        mailer.await(email("carol"), "Another kitchen");
        assertThat(week("carol", first).at("/meals/0/changed").asBoolean()).isTrue();
        fulfilmentCycle.run();
        assertThat(cases()).isEmpty();
    }

    @Test
    void aCriticalCaseThatNobodyTakesCallsForHelpOnce() throws Exception {
        acceptedByBob();
        decide("operator", verificationOf("bob", kitchenOrganisation, kitchen), "SUSPENDED");
        eventually(() -> cases().size() == 1);
        clock.set(clock.instant().plus(Duration.ofMinutes(16)));
        fulfilmentCycle.run();
        mailer.await(email("operator"), "Nobody has taken it");
        assertThat(ok("POST", caseUrl(cases().get(0)) + "/take", "operator", null)
                        .at("/summary/owner")
                        .isNull())
                .isFalse();
    }
}
