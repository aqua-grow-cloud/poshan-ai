package com.poshanai.settings;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Business parameters: a start date, a second person, and nothing changes for a week that has begun. */
class ParameterIT extends CommercialIntegrationTest {

    private static final String CHANGES = "/api/v1/operator/parameters/changes";

    @Autowired
    private SettingsService settingsService;

    @BeforeEach
    void twoAdministrators() throws Exception {
        permit("alice", "CONFIGURATION");
        permit("bob", "CONFIGURATION");
    }

    @Test
    void aChangeCountsFromItsStartDateOnceASecondPersonApproved() throws Exception {
        LocalDate start = LocalDate.now().plusDays(30);
        UUID change = uuid(propose("LONGEST_PAUSE_WEEKS", "12", start), "id");
        assertThat(value(start)).isEqualTo(8);

        assertThat(status("POST", CHANGES + "/" + change + "/decision", "alice", Map.of("approve", true)))
                .isEqualTo(403);
        ok("POST", CHANGES + "/" + change + "/decision", "bob", Map.of("approve", true));

        assertThat(value(start.minusDays(1))).isEqualTo(8);
        assertThat(value(start)).isEqualTo(12);
        JsonNode history = ok("GET", "/api/v1/operator/parameters/LONGEST_PAUSE_WEEKS/history", "alice", null);
        assertThat(history.get(0).get("previousValue").asText()).isEqualTo("8");
        assertThat(history.get(0).get("value").asText()).isEqualTo("12");
        assertThat(history.get(0).get("proposedBy").asText()).isNotBlank();
        assertThat(history.get(0).get("decidedBy").asText()).isNotBlank();
        assertThat(status("POST", CHANGES + "/" + change + "/decision", "bob", Map.of("approve", false)))
                .isEqualTo(409);
    }

    @Test
    void aRejectedChangeChangesNothing() throws Exception {
        LocalDate start = LocalDate.now().plusDays(3);
        UUID change = uuid(propose("LONGEST_PAUSE_WEEKS", "12", start), "id");
        ok("POST", CHANGES + "/" + change + "/decision", "bob", Map.of("approve", false));

        assertThat(value(start)).isEqualTo(8);
    }

    @Test
    void anAreaCanHaveItsOwnValue() throws Exception {
        UUID area = area("Stuttgart", "70173");
        LocalDate start = LocalDate.now().plusDays(3);
        UUID own = uuid(
                ok(
                        "POST",
                        CHANGES,
                        "alice",
                        Map.of(
                                "parameter",
                                "DELIVERY_FEE_CENTS",
                                "areaId",
                                area,
                                "value",
                                "250",
                                "effectiveFrom",
                                start.toString())),
                "id");
        ok("POST", CHANGES + "/" + own + "/decision", "bob", Map.of("approve", true));

        assertThat(settingsService.number(BusinessParameter.DELIVERY_FEE_CENTS, area, start))
                .isEqualTo(250);
        assertThat(valueIn("DE", BusinessParameter.DELIVERY_FEE_CENTS, start)).isEqualTo("0");
    }

    @Test
    void aCountryCanHaveItsOwnValue() throws Exception {
        UUID stuttgart = area("Stuttgart", "70173");
        UUID hyderabad = areaIn("IN", "Hyderabad", "500001");
        LocalDate start = LocalDate.now().plusDays(3);
        approve(in(null, "LONGEST_PAUSE_WEEKS", "10", start));
        approve(in("IN", "LONGEST_PAUSE_WEEKS", "4", start));
        // Decided last, but the value of a country still counts there.
        approve(in(null, "LONGEST_PAUSE_WEEKS", "11", start));
        assertThat(settingsService.number(BusinessParameter.LONGEST_PAUSE_WEEKS, stuttgart, start))
                .isEqualTo(11);
        assertThat(settingsService.number(BusinessParameter.LONGEST_PAUSE_WEEKS, hyderabad, start))
                .isEqualTo(4);

        Map<String, Object> own = in(null, "LONGEST_PAUSE_WEEKS", "6", start);
        own.put("areaId", hyderabad);
        approve(own);
        assertThat(settingsService.number(BusinessParameter.LONGEST_PAUSE_WEEKS, hyderabad, start))
                .isEqualTo(6);
        assertThat(valueIn("IN", BusinessParameter.LONGEST_PAUSE_WEEKS, start)).isEqualTo("4");
        own.put("market", "DE");
        assertThat(status("POST", CHANGES, "alice", own)).isEqualTo(400);
        assertThat(status("POST", CHANGES, "alice", in("FR", "LONGEST_PAUSE_WEEKS", "4", start)))
                .isEqualTo(400);
    }

    @Test
    void anAmountCountsInOneCountryAndHasItsLimits() throws Exception {
        LocalDate start = LocalDate.now().plusDays(3);
        String limit = "REFUND_SECOND_APPROVAL_CENTS";
        JsonNode all = ok("GET", "/api/v1/operator/parameters", "alice", null);
        JsonNode refunds = all.valueStream()
                .filter(item -> item.get("parameter").asText().equals(limit))
                .findFirst()
                .orElseThrow();
        assertThat(refunds.get("amount").asBoolean()).isTrue();
        assertThat(refunds.at("/values/0/currentValue").asText()).isEqualTo("5000");
        assertThat(refunds.at("/values/1/market").asText()).isEqualTo("IN");
        assertThat(refunds.at("/values/1/defaultValue").asText()).isEqualTo("100000");

        assertThat(call("POST", CHANGES, "alice", in(null, limit, "6000", start))
                        .body())
                .contains("needs a country");
        assertThat(status("POST", CHANGES, "alice", in("DE", limit, "2000000", start)))
                .isEqualTo(400);
        approve(in("IN", limit, "2000000", start));
        assertThat(valueIn("IN", BusinessParameter.REFUND_SECOND_APPROVAL_CENTS, start))
                .isEqualTo("2000000");
        assertThat(valueIn("DE", BusinessParameter.REFUND_SECOND_APPROVAL_CENTS, start))
                .isEqualTo("5000");
    }

    @Test
    void theStepsStayInOrderInEveryCountry() throws Exception {
        LocalDate start = LocalDate.now().plusDays(10);
        approve(in("IN", "WEEKLY_LOCK", "TUESDAY 12:00", start));
        approve(in("IN", "PAYMENT_RETRY_END", "WEDNESDAY 18:00", start));
        // Fine for Germany, but in India the last try would then come before the lock.
        assertThat(status("POST", CHANGES, "alice", in("DE", "WEEKLY_LOCK", "THURSDAY 17:00", start)))
                .isEqualTo(201);
        assertThat(status("POST", CHANGES, "alice", in("IN", "WEEKLY_LOCK", "THURSDAY 11:00", start)))
                .isEqualTo(409);
        // A general change reaches countries that keep some of their own steps.
        assertThat(status("POST", CHANGES, "alice", in(null, "KITCHEN_RESPONSE", "THURSDAY 17:00", start)))
                .isEqualTo(409);
    }

    @Test
    void whereANoticeIsDueThePaymentNeedsADayAfterTheLock() throws Exception {
        LocalDate start = LocalDate.now().plusDays(10);
        HttpResponse<String> late = call("POST", CHANGES, "alice", in("IN", "WEEKLY_LOCK", "WEDNESDAY 17:01", start));
        assertThat(late.statusCode()).as(late.body()).isEqualTo(409);
        assertThat(late.body()).contains("India", "25 hours");
        assertThat(status("POST", CHANGES, "alice", in("IN", "WEEKLY_LOCK", "WEDNESDAY 17:00", start)))
                .isEqualTo(201);
        assertThat(status("POST", CHANGES, "alice", in("DE", "WEEKLY_LOCK", "WEDNESDAY 17:01", start)))
                .isEqualTo(201);
    }

    @Test
    void aDayBeginsFirstInTheEast() throws Exception {
        clock.set(Instant.parse("2027-01-04T20:00:00Z")); // the 4th in Berlin, already the 5th in India
        LocalDate fifth = LocalDate.of(2027, 1, 5);
        assertThat(status("POST", CHANGES, "alice", in("DE", "LONGEST_PAUSE_WEEKS", "9", fifth)))
                .isEqualTo(201);
        assertThat(status("POST", CHANGES, "alice", in("IN", "LONGEST_PAUSE_WEEKS", "9", fifth)))
                .isEqualTo(400);
        assertThat(status("POST", CHANGES, "alice", in(null, "LONGEST_PAUSE_WEEKS", "9", fifth)))
                .isEqualTo(400);
    }

    @ParameterizedTest
    @CsvSource({
        "LONGEST_PAUSE_WEEKS,0",
        "LONGEST_PAUSE_WEEKS,many",
        "WEEKLY_LOCK,THURSDAY",
        "WEEKLY_LOCK,SOMEDAY 12:00",
        "WINDOW_MORNING,08:00-06:00",
        "MEAL_TIME_LUNCH,25:00"
    })
    void aValueThatMakesNoSenseIsRefused(String parameter, String value) throws Exception {
        assertThat(call(
                                "POST",
                                CHANGES,
                                "alice",
                                body(parameter, value, LocalDate.now().plusDays(3)))
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void theStartIsNeverTodayOrEarlier() throws Exception {
        assertThat(status("POST", CHANGES, "alice", body("LONGEST_PAUSE_WEEKS", "9", LocalDate.now())))
                .isEqualTo(400);
    }

    @Test
    void theWeeklyStepsStayInOrder() throws Exception {
        LocalDate start = LocalDate.now().plusDays(10);
        // Kitchens would have to answer before the week is locked.
        assertThat(status("POST", CHANGES, "alice", body("KITCHEN_RESPONSE", "THURSDAY 09:00", start)))
                .isEqualTo(409);
        // Fine today, but it collides with a change that has already been approved for later.
        UUID later = uuid(propose("PAYMENT_RETRY_END", "THURSDAY 13:00", start.plusDays(20)), "id");
        ok("POST", CHANGES + "/" + later + "/decision", "bob", Map.of("approve", true));
        assertThat(status("POST", CHANGES, "alice", body("WEEKLY_LOCK", "THURSDAY 14:00", start)))
                .isEqualTo(409);
    }

    @Test
    void itTakesThePermission() throws Exception {
        assertThat(status("GET", "/api/v1/operator/parameters", "carol", null)).isEqualTo(403);
        assertThat(status(
                        "POST",
                        CHANGES,
                        "carol",
                        body("LONGEST_PAUSE_WEEKS", "9", LocalDate.now().plusDays(3))))
                .isEqualTo(403);
        // Being the operator is not enough.
        assertThat(status("GET", "/api/v1/operator/parameters", "operator", null))
                .isEqualTo(403);
    }

    private void approve(Map<String, Object> proposal) throws Exception {
        UUID change = uuid(ok("POST", CHANGES, "alice", proposal), "id");
        ok("POST", CHANGES + "/" + change + "/decision", "bob", Map.of("approve", true));
    }

    private static Map<String, Object> in(String market, String parameter, String value, LocalDate from) {
        Map<String, Object> proposal = new HashMap<>(body(parameter, value, from));
        proposal.put("market", market);
        return proposal;
    }

    private String valueIn(String market, BusinessParameter parameter, LocalDate day) {
        return settingsService.value(parameter, new ParameterScope(market, null), day);
    }

    private int value(LocalDate day) {
        return Integer.parseInt(valueIn("DE", BusinessParameter.LONGEST_PAUSE_WEEKS, day));
    }

    private JsonNode propose(String parameter, String value, LocalDate from) throws Exception {
        return ok("POST", CHANGES, "alice", body(parameter, value, from));
    }

    private static Map<String, Object> body(String parameter, String value, LocalDate from) {
        return Map.of("parameter", parameter, "value", value, "effectiveFrom", from.toString());
    }
}
