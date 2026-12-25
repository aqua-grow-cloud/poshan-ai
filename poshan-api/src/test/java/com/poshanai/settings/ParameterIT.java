package com.poshanai.settings;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.time.LocalDate;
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
        assertThat(settingsService.number(BusinessParameter.DELIVERY_FEE_CENTS, null, start))
                .isZero();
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

    private int value(LocalDate day) {
        return settingsService.number(BusinessParameter.LONGEST_PAUSE_WEEKS, null, day);
    }

    private JsonNode propose(String parameter, String value, LocalDate from) throws Exception {
        return ok("POST", CHANGES, "alice", body(parameter, value, from));
    }

    private static Map<String, Object> body(String parameter, String value, LocalDate from) {
        return Map.of("parameter", parameter, "value", value, "effectiveFrom", from.toString());
    }
}
