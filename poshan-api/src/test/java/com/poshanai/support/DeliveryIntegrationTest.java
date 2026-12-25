package com.poshanai.support;

import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import tools.jackson.databind.JsonNode;

/** Carol's week is accepted by bob's kitchen and divided into runs; Dave delivers at midday. */
public abstract class DeliveryIntegrationTest extends FulfilmentIntegrationTest {

    protected static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    protected UUID courier;
    protected String courierUrl;
    protected LocalDate sunday;

    @BeforeEach
    void plannedRuns() throws Exception {
        courier = deliveryPartner("dave", "Dave Bikes");
        courierUrl = "/api/v1/organisations/" + courier;
        sunday = first.minusDays(1);
        moreCustomers();
        acceptedByBob();
        workAt(first.minusDays(2), "12:00");
    }

    /** For tests that need several stops. Runs on Thursday noon, before the kitchens are chosen. */
    protected void moreCustomers() throws Exception {}

    protected void alsoFor(String user) throws Exception {
        customer(user);
        clock.set(at(first.minusDays(4), "11:00"));
        subscribe(user, "card");
        goTo(first.minusDays(4), "12:00");
    }

    protected UUID deliveryPartner(String owner, String name) throws Exception {
        UUID organisation = approvedOrganisation(owner, "DELIVERY", name);
        List<Object> slots = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            slots.add(Map.of("areaId", area, "window", "MIDDAY", "weekday", day.name()));
        }
        ok("PUT", "/api/v1/organisations/" + organisation + "/availability", owner, Map.of("slots", slots));
        payRate(organisation, "BOX_DELIVERED", 350);
        return organisation;
    }

    protected JsonNode runs() throws Exception {
        return ok("GET", "/api/v1/operator/areas/" + area + "/runs/" + first, "operator", null);
    }

    protected String operatorRun(int index) throws Exception {
        return "/api/v1/operator/runs/" + uuid(runs().get(index), "id");
    }

    protected JsonNode offers(String user, UUID organisation) throws Exception {
        return ok("GET", "/api/v1/organisations/" + organisation + "/delivery-offers", user, null);
    }

    protected String acceptance(UUID organisation, JsonNode offer) {
        return "/api/v1/organisations/" + organisation + "/delivery-offers/" + uuid(offer, "id") + "/acceptance";
    }

    /** Monday's run is confirmed and accepted by Dave. Returns its address in the API. */
    protected String acceptedRun() throws Exception {
        ok("POST", operatorRun(0) + "/confirmation", "operator", null);
        JsonNode run = ok("POST", acceptance(courier, offers("dave", courier).get(0)), "dave", Map.of());
        return courierUrl + "/runs/" + uuid(run, "id");
    }

    protected JsonNode myRun(String user, UUID organisation, int index) throws Exception {
        return ok("GET", "/api/v1/organisations/" + organisation + "/runs", user, null)
                .get(index);
    }

    protected void cookedAndPacked() throws Exception {
        clock.set(at(sunday, "08:00"));
        cook(sunday);
        pack(sunday);
        clock.set(at(first, "10:00"));
    }

    protected String handover(JsonNode run) {
        return kitchenUrl + "/handovers/" + run.get("code").asText();
    }

    protected void scanBoth(String runUrl, JsonNode run, String boxCode) throws Exception {
        ok("POST", handover(run) + "/boxes", "bob", Map.of("boxCode", boxCode));
        ok("POST", runUrl + "/boxes", "dave", Map.of("boxCode", boxCode));
    }

    /** Dave has all boxes and is on his way. */
    protected String runOnTheWay() throws Exception {
        String url = acceptedRun();
        cookedAndPacked();
        JsonNode run = myRun("dave", courier, 0);
        for (JsonNode stop : run.get("stops")) {
            scanBoth(url, run, stop.get("boxCode").asText());
        }
        int boxes = run.get("stops").size();
        ok("POST", handover(run) + "/confirmation", "bob", Map.of("boxes", boxes, "celsius", 4));
        ok("POST", url + "/receipt", "dave", Map.of("boxes", boxes, "goodCondition", true));
        clock.set(at(first, "10:55"));
        ok("POST", url + "/start", "dave", null);
        return url;
    }

    protected String stop(String runUrl, JsonNode stop) {
        return runUrl + "/stops/" + uuid(stop, "id");
    }

    protected HttpResponse<String> hand(String runUrl, JsonNode stop, String code) throws Exception {
        return uploadTo(
                "dave",
                stop(runUrl, stop) + "/delivery?boxCode=" + stop.get("boxCode").asText() + "&handoverCode=" + code
                        + "&at=" + clock.instant(),
                "image/png",
                PNG);
    }

    protected String codeOf(String user) throws Exception {
        return week(user, first).at("/meals/0/handoverCode").asText();
    }
}
