package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.DeliveryIntegrationTest;
import java.net.http.HttpResponse;
import java.sql.Date;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** From the kitchen door to the customer's. */
class DeliveryIT extends DeliveryIntegrationTest {

    @Override
    protected void moreCustomers() throws Exception {
        alsoFor("alice");
    }

    private JsonNode stopOf(String user, JsonNode run) throws Exception {
        String box = jdbcTemplate.queryForObject(
                "SELECT code FROM fulfilment.box WHERE user_id = ? AND service_date = ?",
                String.class,
                userId(user),
                Date.valueOf(first));
        for (JsonNode stop : run.get("stops")) {
            if (stop.get("boxCode").asText().equals(box)) {
                return stop;
            }
        }
        throw new AssertionError("no stop for " + user);
    }

    @Test
    void bothSidesScanAndConfirmBeforeTheBoxesLeave() throws Exception {
        String url = acceptedRun();
        JsonNode run = myRun("dave", courier, 0);
        String one = run.at("/stops/0/boxCode").asText();
        String two = run.at("/stops/1/boxCode").asText();
        // Not packed yet.
        assertThat(status("POST", handover(run) + "/boxes", "bob", Map.of("boxCode", one)))
                .isEqualTo(409);
        cookedAndPacked();
        String foreign = jdbcTemplate.queryForObject(
                "SELECT code FROM fulfilment.box WHERE service_date = ? LIMIT 1",
                String.class,
                Date.valueOf(first.plusDays(1)));
        HttpResponse<String> wrong = call("POST", handover(run) + "/boxes", "bob", Map.of("boxCode", foreign));
        assertThat(wrong.statusCode()).isEqualTo(409);
        assertThat(wrong.body()).contains("does not belong to this run");
        assertThat(status("GET", handover(run), "dave", null)).isEqualTo(404);
        assertThat(ok("GET", handover(run), "bob", null).toString()).doesNotContain("Königstraße");

        ok("POST", handover(run) + "/boxes", "bob", Map.of("boxCode", one));
        assertThat(status("POST", handover(run) + "/confirmation", "bob", Map.of("boxes", 1, "celsius", 4)))
                .isEqualTo(409);
        ok("POST", url + "/boxes", "dave", Map.of("boxCode", one));
        scanBoth(url, run, two);
        assertThat(status("POST", handover(run) + "/confirmation", "bob", Map.of("boxes", 1, "celsius", 4)))
                .isEqualTo(409);
        assertThat(status("POST", handover(run) + "/confirmation", "bob", Map.of("boxes", 2, "celsius", 12)))
                .isEqualTo(409);
        ok("POST", handover(run) + "/confirmation", "bob", Map.of("boxes", 2, "celsius", 4));
        assertThat(status("POST", url + "/start", "dave", null)).isEqualTo(409);
        ok("POST", url + "/receipt", "dave", Map.of("boxes", 2, "goodCondition", true));
        JsonNode record = ok("GET", handover(run), "bob", null);
        assertThat(record.get("status").asText()).isEqualTo("COLLECTED");
        assertThat(record.get("boxesHandedOver").asInt()).isEqualTo(2);
        assertThat(record.get("confirmedByKitchen").asText()).isNotBlank();
        assertThat(record.get("confirmedByDriver").asText()).isNotBlank();
        assertThat(count("SELECT count(*) FROM fulfilment.batch WHERE status = 'HANDED_OVER'"))
                .isEqualTo(2);
    }

    @Test
    void aMissingBoxGetsItsOwnRunAndTheOthersLeave() throws Exception {
        String url = acceptedRun();
        cookedAndPacked();
        JsonNode run = myRun("dave", courier, 0);
        scanBoth(url, run, run.at("/stops/0/boxCode").asText());
        ok("POST", handover(run) + "/confirmation", "bob", Map.of("boxes", 1, "celsius", 4));
        JsonNode mine = ok("POST", url + "/receipt", "dave", Map.of("boxes", 1, "goodCondition", true));
        assertThat(mine.get("status").asText()).isEqualTo("COLLECTED");
        assertThat(mine.get("stops")).hasSize(1);
        JsonNode open = cases();
        assertThat(open.toString()).contains("BOX_MISSING");
        workAt(first, "13:00");
        // Nobody fetched it within its window: refunded without a request.
        assertThat(refundedCents()).isEqualTo(2_000);
    }

    @Test
    void theCustomerSeesDriverTimeAndCodeAndTheCodeProvesTheDelivery() throws Exception {
        String url = runOnTheWay();
        JsonNode meal = week("carol", first).at("/meals/0");
        assertThat(meal.get("status").asText()).isEqualTo("OUT_FOR_DELIVERY");
        assertThat(meal.get("driver").asText()).isEqualTo("Dave");
        assertThat(meal.get("expectedAt").isNull()).isFalse();
        mailer.await(email("carol"), "on their way");
        JsonNode run = myRun("dave", courier, 0);
        assertThat(run.toString()).doesNotContain("handoverCode");
        JsonNode stop = stopOf("carol", run);
        JsonNode other = stopOf("alice", run);
        String code = codeOf("carol");
        String wrongCode = code.equals("0000") ? "1111" : "0000";
        clock.set(at(first, "11:10"));

        HttpResponse<String> otherBox = uploadTo(
                "dave",
                stop(url, stop) + "/delivery?boxCode=" + other.get("boxCode").asText() + "&handoverCode=" + code,
                "image/png",
                PNG);
        assertThat(otherBox.statusCode()).isEqualTo(409);
        assertThat(otherBox.body()).contains("another address");
        assertThat(hand(url, stop, wrongCode).statusCode()).isEqualTo(409);
        assertThat(hand(url, stop, code).statusCode()).isEqualTo(200);
        // Sent again after a lost connection.
        assertThat(hand(url, stop, code).statusCode()).isEqualTo(200);
        assertThat(week("carol", first).at("/meals/0/status").asText()).isEqualTo("DELIVERED");
        assertThat(week("carol", first).at("/meals/0/handoverCode").isNull()).isTrue();
        mailer.await(email("carol"), "have arrived");
        assertThat(count("SELECT count(*) FROM payment.earning WHERE kind = 'BOX_DELIVERED'"))
                .isEqualTo(1);

        clock.set(at(first, "11:11").plus(Duration.ofHours(24)));
        JsonNode later = stopOf("carol", myRun("dave", courier, 0));
        assertThat(later.get("address").isNull()).isTrue();
    }

    @Test
    void theClockOfAPhoneMayBeALittleWrong() throws Exception {
        String url = runOnTheWay();
        JsonNode stop = stopOf("carol", myRun("dave", courier, 0));
        String delivery = stop(url, stop) + "/delivery?boxCode="
                + stop.get("boxCode").asText() + "&handoverCode=" + codeOf("carol") + "&at=";
        clock.set(at(first, "11:10"));
        assertThat(uploadTo("dave", delivery + at(first, "11:20"), "image/png", PNG)
                        .statusCode())
                .isEqualTo(400);
        assertThat(uploadTo("dave", delivery + at(first, "10:40"), "image/png", PNG)
                        .statusCode())
                .isEqualTo(400);
        assertThat(uploadTo("dave", delivery + at(first, "11:12"), "image/png", PNG)
                        .statusCode())
                .isEqualTo(200);
        assertThat(stopOf("carol", myRun("dave", courier, 0)).get("finishedAt").asText())
                .isEqualTo(at(first, "11:10").toString());
    }

    @Test
    void theCodeCannotBeGuessed() throws Exception {
        String url = runOnTheWay();
        JsonNode stop = stopOf("carol", myRun("dave", courier, 0));
        String code = codeOf("carol");
        String wrongCode = code.equals("0000") ? "1111" : "0000";
        for (int i = 0; i < 5; i++) {
            assertThat(hand(url, stop, wrongCode).statusCode()).isEqualTo(409);
        }
        HttpResponse<String> blocked = hand(url, stop, code);
        assertThat(blocked.statusCode()).isEqualTo(409);
        assertThat(blocked.body()).contains("Too many");
    }

    @Test
    void aBoxIsLeftOnlyWhereTheCustomerAllowsIt() throws Exception {
        String url = runOnTheWay();
        jdbcTemplate.update("UPDATE customer.delivery_address SET unattended_allowed = (user_id = ?)", userId("alice"));
        JsonNode run = myRun("dave", courier, 0);
        JsonNode carol = stopOf("carol", run);
        JsonNode alice = stopOf("alice", run);
        String query = "/delivery?boxCode=";
        HttpResponse<String> refused =
                uploadTo("dave", stop(url, carol) + query + carol.get("boxCode").asText(), "image/png", PNG);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("does not allow");
        assertThat(uploadTo(
                                "dave",
                                stop(url, alice) + query + alice.get("boxCode").asText(),
                                "image/png",
                                PNG)
                        .statusCode())
                .isEqualTo(200);
        String photo = "/api/v1/operator/deliveries/" + uuid(alice, "id") + "/photo";
        assertThat(status("GET", photo, "operator", null)).isEqualTo(200);
        assertThat(status("GET", photo, "dave", null)).isEqualTo(403);
    }

    @Test
    void anAbsentCustomerPaysOnlyAfterACallAndAWait() throws Exception {
        String url = runOnTheWay();
        jdbcTemplate.update("UPDATE customer.delivery_address SET unattended_allowed = FALSE");
        JsonNode run = myRun("dave", courier, 0);
        JsonNode carol = stopOf("carol", run);
        String fail = stop(url, carol) + "/failure?note=Nobody&reason=CUSTOMER_ABSENT";
        assertThat(uploadTo("dave", fail, "image/png", PNG).statusCode()).isEqualTo(409);
        ok("POST", stop(url, carol) + "/contact", "dave", null);
        clock.set(at(first, "11:04"));
        assertThat(uploadTo("dave", fail, "image/png", PNG).statusCode()).isEqualTo(409);
        clock.set(at(first, "11:05"));
        assertThat(uploadTo("dave", fail, "image/png", PNG).statusCode()).isEqualTo(200);
        assertThat(meals("FAILED")).isEqualTo(2);
        assertThat(refundedCents()).isZero();
        assertThat(mailer.await(email("carol"), "will not come").text()).contains("not refunded");
        // The other stop goes on as planned.
        JsonNode alice = stopOf("alice", myRun("dave", courier, 0));
        assertThat(alice.get("status").asText()).isEqualTo("EN_ROUTE");
    }

    @Test
    void aDamagedBoxIsRefundedAtOnce() throws Exception {
        String url = runOnTheWay();
        JsonNode carol = stopOf("carol", myRun("dave", courier, 0));
        assertThat(uploadTo("dave", stop(url, carol) + "/failure?note=Crushed&reason=DAMAGED", "image/png", PNG)
                        .statusCode())
                .isEqualTo(200);
        assertThat(refundedCents()).isEqualTo(2_000);
        assertThat(count("SELECT count(*) FROM payment.earning WHERE kind = 'BOX_DELIVERED'"))
                .isZero();
    }

    @Test
    void aSecondDriverTakesOverAfterABreakdown() throws Exception {
        UUID second = deliveryPartner("bob", "Bob Bikes");
        String url = runOnTheWay();
        clock.set(at(first, "11:05"));
        JsonNode carol = stopOf("carol", myRun("dave", courier, 0));
        assertThat(hand(url, carol, codeOf("carol")).statusCode()).isEqualTo(200);
        ok("POST", url + "/breakdown", "dave", Map.of("reason", "Flat tyre"));
        assertThat(cases().toString()).contains("COURIER_BREAKDOWN");
        // Dave was not asked for the new run before, so the operator names the partner.
        UUID next = jdbcTemplate.queryForObject(
                "SELECT id FROM fulfilment.delivery_run WHERE taken_over_from IS NOT NULL", UUID.class);
        ok(
                "POST",
                "/api/v1/operator/runs/" + next + "/assignment",
                "operator",
                Map.of("courierId", second, "note", "Bob is close"));
        String bob = "/api/v1/organisations/" + second + "/runs/" + next;
        JsonNode run = myRun("bob", second, 0);
        assertThat(run.get("takenOver").asBoolean()).isTrue();
        ok(
                "POST",
                bob + "/boxes",
                "bob",
                Map.of("boxCode", run.at("/stops/0/boxCode").asText()));
        ok("POST", bob + "/receipt", "bob", Map.of("boxes", 1, "goodCondition", true));
        ok("POST", bob + "/start", "bob", null);
        assertThat(week("alice", first).at("/meals/0/changed").asBoolean()).isTrue();
        assertThat(uploadTo(
                                "bob",
                                bob + "/stops/" + uuid(run.at("/stops/0"), "id") + "/delivery?boxCode="
                                        + run.at("/stops/0/boxCode").asText() + "&handoverCode=" + codeOf("alice"),
                                "image/png",
                                PNG)
                        .statusCode())
                .isEqualTo(200);
        fulfilmentCycle.run();
        assertThat(cases()).isEmpty();
        assertThat(meals("DELIVERED")).isEqualTo(4);
    }

    @Test
    void foodThatNobodyTakesOverIsRefunded() throws Exception {
        String url = runOnTheWay();
        ok("POST", url + "/breakdown", "dave", Map.of("reason", "Accident"));
        workAt(first, "13:00");
        assertThat(meals("FAILED")).isEqualTo(4);
        assertThat(refundedCents()).isEqualTo(4_000);
    }

    @Test
    void aLateDriverIsReportedAndARunCanBeGivenBack() throws Exception {
        String url = acceptedRun();
        cookedAndPacked();
        workAt(first, "10:16");
        assertThat(cases().toString()).contains("PICKUP_LATE");
        ok("POST", url + "/withdrawal", "dave", Map.of("reason", "Ill"));
        assertThat(runs().at("/0/status").asText()).isEqualTo("SEARCHING");
        assertThat(ok("GET", courierUrl + "/runs", "dave", null)).isEmpty();
    }

    @Test
    void aDriverSeesOnlyTheirOwnRuns() throws Exception {
        String url = acceptedRun();
        UUID bob = userId("bob");
        jdbcTemplate.update(
                "INSERT INTO partner.organisation_membership (id, organisation_id, user_id, role, status, joined_at,"
                        + " updated_at, may_accept_work, version) VALUES (gen_random_uuid(), ?, ?, 'STAFF', 'ACTIVE',"
                        + " now(), now(), FALSE, 0)",
                courier,
                bob);
        assertThat(ok("GET", courierUrl + "/runs", "bob", null)).isEmpty();
        assertThat(status("POST", url + "/start", "bob", null)).isEqualTo(404);
        assertThat(status("GET", courierUrl + "/delivery-offers", "bob", null)).isEqualTo(403);
        assertThat(status("GET", courierUrl + "/runs", "carol", null)).isEqualTo(404);
        assertThat(status("POST", url + "/start", "carol", null)).isEqualTo(404);
        // Dave plans, Bob drives: Dave still sees the run but no address any more.
        ok("PUT", url + "/driver", "dave", Map.of("driverId", bob));
        assertThat(myRun("dave", courier, 0).at("/stops/0/address").isNull()).isTrue();
        assertThat(myRun("dave", courier, 0).get("mine").asBoolean()).isFalse();
        assertThat(myRun("bob", courier, 0).get("mine").asBoolean()).isTrue();
        assertThat(myRun("bob", courier, 0).at("/stops/0/address").isNull()).isFalse();
        assertThat(status("PUT", url + "/driver", "dave", Map.of("driverId", userId("carol"))))
                .isEqualTo(409);
    }

    @Test
    void theDriverChoosesTheOrder() throws Exception {
        String url = runOnTheWay();
        JsonNode run = myRun("dave", courier, 0);
        UUID one = uuid(run.at("/stops/0"), "id");
        UUID two = uuid(run.at("/stops/1"), "id");
        assertThat(status("PUT", url + "/order", "dave", Map.of("stopIds", List.of(two))))
                .isEqualTo(400);
        JsonNode changed = ok("PUT", url + "/order", "dave", Map.of("stopIds", List.of(two, one)));
        assertThat(uuid(changed.at("/stops/0"), "id")).isEqualTo(two);
        assertThat(changed.at("/stops/0/expectedAt").asText())
                .isEqualTo(at(first, "11:10").toString());
    }

    private JsonNode figures(String user, Object from, Object to) throws Exception {
        return ok("GET", figuresUrl() + "?from=" + from + "&to=" + to, user, null);
    }

    private String figuresUrl() {
        return "/api/v1/operator/areas/" + area + "/figures";
    }

    @Test
    void theFiguresOfADayEqualTheRecordsBehindThem() throws Exception {
        String url = runOnTheWay();
        JsonNode before = figures("operator", first, first);
        assertThat(before).hasSize(1);
        int confirmed = before.at("/0/confirmed").asInt();
        assertThat(confirmed).isPositive();
        assertThat(before.at("/0/onTheWay").asInt()).isEqualTo(confirmed);
        assertThat(uuid(before.get(0), "kitchenId")).isEqualTo(kitchen);
        assertThat(before.at("/0/kitchen").asText()).isNotBlank();

        JsonNode run = myRun("dave", courier, 0);
        clock.set(at(first, "11:10"));
        assertThat(hand(url, stopOf("carol", run), codeOf("carol")).statusCode())
                .isEqualTo(200);
        uploadTo("dave", stop(url, stopOf("alice", run)) + "/failure?reason=DAMAGED&note=Fell", "image/png", PNG);

        JsonNode after = figures("operator", first, first).get(0);
        JsonNode records = ok("GET", figuresUrl() + "/" + first + "/meals", "operator", null);
        assertThat(after.get("confirmed").asInt()).isEqualTo(confirmed).isEqualTo(records.size());
        assertThat(after.get("delivered").asInt()).isPositive().isEqualTo(withStatus(records, "DELIVERED"));
        assertThat(after.get("failed").asInt()).isPositive().isEqualTo(withStatus(records, "FAILED"));
        assertThat(after.get("delivered").asInt() + after.get("failed").asInt()).isEqualTo(confirmed);
        // Nobody needs to know here whose meal it is.
        assertThat(records.toString()).doesNotContain("Carol", userId("carol").toString());
    }

    private static int withStatus(JsonNode records, String status) {
        int count = 0;
        for (JsonNode meal : records) {
            count += meal.get("status").asText().equals(status) ? 1 : 0;
        }
        return count;
    }

    @Test
    void onlyOperationsSeesTheFiguresAndOnlyOfOneMonthAtOnce() throws Exception {
        String month = "?from=" + first + "&to=" + first.plusDays(30);
        assertThat(status("GET", figuresUrl() + month, "bob", null)).isEqualTo(403);
        assertThat(status("GET", figuresUrl() + "/" + first + "/meals", "bob", null))
                .isEqualTo(403);
        assertThat(status("GET", figuresUrl() + month, "operator", null)).isEqualTo(200);
        assertThat(status("GET", figuresUrl() + "?from=" + first + "&to=" + first.plusDays(31), "operator", null))
                .isEqualTo(400);
        assertThat(status("GET", figuresUrl() + "?from=" + first + "&to=" + first.minusDays(1), "operator", null))
                .isEqualTo(400);
        assertThat(ok("GET", "/api/v1/operator/areas/" + UUID.randomUUID() + "/figures" + month, "operator", null))
                .isEmpty();
    }
}
