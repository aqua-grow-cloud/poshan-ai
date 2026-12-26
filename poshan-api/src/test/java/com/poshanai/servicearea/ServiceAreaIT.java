package com.poshanai.servicearea;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Areas: who sets them up, when one may open, and what a visitor learns about a postcode. */
class ServiceAreaIT extends CommercialIntegrationTest {

    private static final String AREAS = "/api/v1/operator/areas";

    @Autowired
    private WeekClock weekClock;

    @Test
    void anAreaOpensOnlyWhenEnoughPartnersServeEveryWindow() throws Exception {
        UUID area = area("Stuttgart", "70173", "70174");
        assertThat(get("/api/v1/coverage?market=DE&postcode=70173").body()).contains("\"covered\":false");
        ok("POST", "/api/v1/coverage/requests", "dave", Map.of("market", "DE", "postcode", "70173"));
        assertThat(status("POST", AREAS + "/" + area + "/open", "operator", null))
                .isEqualTo(409);

        UUID kitchens = organisation("alice", "KITCHEN", "Kitchens");
        approvedKitchen("alice", kitchens, "West", "70173");
        approvedKitchen("alice", kitchens, "East", "70174");
        availableAlways("bob", approvedOrganisation("bob", "DELIVERY", "Bike One"), area);
        JsonNode almost = ok("GET", AREAS + "/" + area + "/readiness", "operator", null);
        assertThat(almost.get("ready").asBoolean()).isFalse();
        assertThat(almost.get("missing")).hasSize(21);

        availableAlways("carol", approvedOrganisation("carol", "DELIVERY", "Bike Two"), area);
        ok("POST", AREAS + "/" + area + "/open", "operator", null);

        assertThat(get("/api/v1/coverage?market=DE&postcode=70173").body()).contains("\"covered\":true");
        assertThat(mailer.await("dave@poshan.test", "now deliver").text()).contains("Stuttgart");
        assertThat(audited("AREA_OPENED", area)).isEqualTo(1);

        ok("POST", AREAS + "/" + area + "/close", "operator", null);
        assertThat(get("/api/v1/coverage?market=DE&postcode=70173").body()).contains("\"covered\":false");
    }

    @Test
    void askingForAClosedPostcodeIsCountedWithoutAnythingAboutThePerson() throws Exception {
        area("Stuttgart", "70173");
        get("/api/v1/coverage?market=DE&postcode=10115");
        get("/api/v1/coverage?market=DE&postcode=10115");

        JsonNode demand = ok("GET", AREAS + "/demand", "operator", null);
        assertThat(demand.get(0).get("postcode").asText()).isEqualTo("10115");
        assertThat(demand.get(0).get("market").asText()).isEqualTo("DE");
        assertThat(demand.get(0).get("requests").asInt()).isEqualTo(2);
        assertThat(get("/api/v1/coverage?market=DE&postcode=1011").statusCode()).isEqualTo(400);
    }

    @Test
    void aPostcodeBelongsToOneArea() throws Exception {
        area("Stuttgart", "70173");
        UUID other = area("Esslingen", "73728");

        assertThat(status("PUT", AREAS + "/" + other + "/postcodes", "operator", Map.of("postcodes", List.of("70173"))))
                .isEqualTo(409);
        ok("PUT", AREAS + "/" + other + "/postcodes", "operator", Map.of("postcodes", List.of("73728", "73730")));
    }

    @Test
    void onlyStaffWithThePermissionManageAreas() throws Exception {
        UUID area = area("Stuttgart", "70173");

        assertThat(status("GET", AREAS, "alice", null)).isEqualTo(403);
        assertThat(status("POST", AREAS + "/" + area + "/open", "alice", null)).isEqualTo(403);
        assertThat(get(AREAS).statusCode()).isEqualTo(401);
    }

    @Test
    void theWeekLocksInLocalTimeAlsoWhenTheClocksChange() throws Exception {
        UUID area = area("Stuttgart", "70173");
        // The clocks in Berlin go forward on 28 March 2027: 12:00 is 11:00 UTC before and 10:00 UTC after.
        assertThat(weekClock.lockOf(area, LocalDate.of(2027, 3, 29))).isEqualTo(Instant.parse("2027-03-25T11:00:00Z"));
        assertThat(weekClock.lockOf(area, LocalDate.of(2027, 4, 5))).isEqualTo(Instant.parse("2027-04-01T10:00:00Z"));

        clock.set(Instant.parse("2027-04-01T09:59:59Z"));
        assertThat(weekClock.firstOpenWeek(area)).isEqualTo(LocalDate.of(2027, 4, 5));
        clock.set(Instant.parse("2027-04-01T10:00:00Z"));
        assertThat(weekClock.firstOpenWeek(area)).isEqualTo(LocalDate.of(2027, 4, 12));
        assertThat(weekClock
                        .windowTimes(area, DeliveryWindow.EVENING_BEFORE, LocalDate.of(2027, 4, 5))
                        .from())
                .isEqualTo(Instant.parse("2027-04-04T15:00:00Z"));
    }
}
