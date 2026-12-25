package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.DeliveryIntegrationTest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Grouping boxes and finding somebody who drives. */
class RunIT extends DeliveryIntegrationTest {

    private UUID second;

    @BeforeEach
    void secondCourier() throws Exception {
        second = deliveryPartner("bob", "Bob Bikes");
    }

    @Override
    protected void moreCustomers() throws Exception {
        alsoFor("alice");
    }

    @Test
    void boxesOfOneKitchenAndWindowAreGroupedAndOfferedOnlyAfterConfirmation() throws Exception {
        JsonNode runs = runs();
        assertThat(runs).hasSize(5);
        assertThat(runs.at("/0/stops")).hasSize(2);
        assertThat(runs.at("/0/minutes").asInt()).isEqualTo(20);
        assertThat(runs.at("/0/pickupAt").asText()).isEqualTo(at(first, "10:00").toString());
        fulfilmentCycle.run();
        assertThat(runs()).hasSize(5);
        assertThat(offers("dave", courier)).isEmpty();
        JsonNode confirmed = ok("POST", operatorRun(0) + "/confirmation", "operator", null);
        assertThat(confirmed.get("offers")).hasSize(1);
        assertThat(status("POST", operatorRun(1) + "/confirmation", "bob", null))
                .isEqualTo(403);
    }

    @Test
    void anOfferHidesNamesPhonesAndStreets() throws Exception {
        ok("POST", operatorRun(0) + "/confirmation", "operator", null);
        boolean dave = !offers("dave", courier).isEmpty();
        JsonNode offer =
                dave ? offers("dave", courier).get(0) : offers("bob", second).get(0);
        assertThat(offer.get("payTotalCents").asInt()).isEqualTo(700);
        assertThat(offer.get("postcodes").toString()).isEqualTo("[\"70173\"]");
        assertThat(offer.toString()).doesNotContain("Königstraße", "+49 171", "Test Person");
        JsonNode run = ok("POST", acceptance(dave ? courier : second, offer), dave ? "dave" : "bob", Map.of());
        assertThat(run.at("/stops/0/address").toString()).contains("Königstraße");
        assertThat(runs().toString()).doesNotContain("Königstraße");
    }

    @Test
    void theNextPartnerIsAskedAfterANoAndAfterSilence() throws Exception {
        ok("POST", operatorRun(0) + "/confirmation", "operator", null);
        boolean daveFirst = !offers("dave", courier).isEmpty();
        UUID one = daveFirst ? courier : second;
        UUID other = daveFirst ? second : courier;
        String oneUser = daveFirst ? "dave" : "bob";
        String otherUser = daveFirst ? "bob" : "dave";
        JsonNode offer = offers(oneUser, one).get(0);
        String offerUrl = "/api/v1/organisations/" + one + "/delivery-offers/" + uuid(offer, "id");
        assertThat(status(
                        "POST",
                        offerUrl.replace(one.toString(), other.toString()) + "/acceptance",
                        otherUser,
                        Map.of()))
                .isEqualTo(404);
        assertThat(status("POST", offerUrl + "/acceptance", otherUser, Map.of()))
                .isEqualTo(404);
        ok("POST", offerUrl + "/rejection", oneUser, Map.of("reason", "Holiday"));
        assertThat(offers(oneUser, one)).isEmpty();
        JsonNode next = offers(otherUser, other);
        assertThat(next).hasSize(1);
        assertThat(cases()).isEmpty();

        clock.set(clock.instant().plus(Duration.ofMinutes(120)));
        HttpResponse<String> late = call("POST", acceptance(other, next.get(0)), otherUser, Map.of());
        assertThat(late.statusCode()).isEqualTo(409);
        assertThat(late.body()).contains("EXPIRED");
        fulfilmentCycle.run();
        JsonNode open = cases();
        assertThat(open).hasSize(1);
        assertThat(open.at("/0/kind").asText()).isEqualTo("NO_COURIER");
        assertThat(open.at("/0/critical").asBoolean()).isFalse();

        workAt(first, "06:00");
        assertThat(cases().at("/0/critical").asBoolean()).isTrue();
        mailer.await(email("operator"), "Critical");

        // A yes on the phone.
        HttpResponse<String> noNote =
                call("POST", operatorRun(0) + "/assignment", "operator", Map.of("courierId", courier));
        assertThat(noNote.statusCode()).isEqualTo(400);
        JsonNode assigned = ok(
                "POST",
                operatorRun(0) + "/assignment",
                "operator",
                Map.of("courierId", courier, "note", "Dave agreed at 6:00"));
        assertThat(assigned.get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(assigned.get("assignNote").asText()).contains("Dave agreed");
        fulfilmentCycle.run();
        assertThat(cases().toString()).doesNotContain(assigned.get("code").asText());
    }

    @Test
    void onlyOneOfTwoPartnersGetsTheRun() throws Exception {
        ok("POST", operatorRun(0) + "/confirmation", "operator", null);
        ok("POST", operatorRun(0) + "/offers", "operator", Map.of("courierIds", List.of(courier, second)));
        String dave = acceptance(courier, offers("dave", courier).get(0));
        String bob = acceptance(second, offers("bob", second).get(0));
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            Future<Integer> one = threads.submit(() -> status("POST", dave, "dave", Map.of()));
            Future<Integer> two = threads.submit(() -> status("POST", bob, "bob", Map.of()));
            assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(count("SELECT count(*) FROM fulfilment.delivery_run WHERE status = 'ACCEPTED'"))
                .isEqualTo(1);
    }

    @Test
    void aRunThatDoesNotFitHasToBeSplit() throws Exception {
        String box = runs().at("/0/stops/0/boxCode").asText();
        UUID run = uuid(runs().get(0), "id");
        assertThat(runs().at("/0/tooLong").asBoolean()).isFalse();
        jdbcTemplate.update("UPDATE fulfilment.delivery_run SET window_to = window_from + interval '10 minutes'");
        assertThat(runs().at("/0/tooLong").asBoolean()).isTrue();
        HttpResponse<String> refused = call("POST", "/api/v1/operator/runs/" + run + "/confirmation", "operator", null);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("too long");
        UUID tuesday = uuid(runs().get(1), "id");
        assertThat(status("POST", "/api/v1/operator/boxes/" + box + "/move", "operator", Map.of("runId", tuesday)))
                .isEqualTo(409);
        ok("POST", "/api/v1/operator/boxes/" + box + "/move", "operator", Map.of());
        assertThat(runs()).hasSize(6);
        ok("POST", "/api/v1/operator/runs/" + run + "/confirmation", "operator", null);
    }

    @Test
    void oneDriverCannotHaveTwoRunsAtOnce() throws Exception {
        String box = runs().at("/0/stops/0/boxCode").asText();
        ok("POST", "/api/v1/operator/boxes/" + box + "/move", "operator", Map.of());
        for (int i = 0; i < 2; i++) {
            ok("POST", operatorRun(i) + "/confirmation", "operator", null);
            assertThat(status(
                            "POST",
                            operatorRun(i) + "/assignment",
                            "operator",
                            Map.of("courierId", courier, "note", "Phone")))
                    .isEqualTo(i == 0 ? 200 : 409);
        }
    }

    @Test
    void aSuspendedPartnerLosesItsRuns() throws Exception {
        ok("POST", operatorRun(0) + "/confirmation", "operator", null);
        ok("POST", operatorRun(0) + "/assignment", "operator", Map.of("courierId", courier, "note", "Phone"));
        decide("operator", verificationOf("dave", courier, null), "SUSPENDED");
        eventually(() -> runs().at("/0/status").asText().equals("SEARCHING"));
        mailer.await(email("dave"), "no longer yours");
        assertThat(status(
                        "POST",
                        operatorRun(0) + "/assignment",
                        "operator",
                        Map.of("courierId", courier, "note", "Phone")))
                .isEqualTo(409);
    }
}
