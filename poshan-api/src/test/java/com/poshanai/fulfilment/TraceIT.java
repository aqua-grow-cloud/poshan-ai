package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.DeliveryIntegrationTest;
import java.net.http.HttpResponse;
import java.sql.Date;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class TraceIT extends DeliveryIntegrationTest {

    private static final String LOTS = "/api/v1/operator/trace/lots?ingredientId=";

    @BeforeEach
    void mayRecall() throws Exception {
        permit("operator", "RECALL");
    }

    @Test
    void aLotLeadsToEveryCustomerAndABoxBackToItsSuppliers() throws Exception {
        cookedAndPacked();
        JsonNode trace = ok("GET", LOTS + lentils + "&lotNo=l-1", "operator", null);
        assertThat(trace.get("meals")).hasSize(1);
        assertThat(trace.at("/meals/0/email").asText()).isEqualTo(email("carol"));
        assertThat(trace.at("/meals/0/phone").asText()).isNotBlank();
        String code = trace.at("/meals/0/boxCode").asText();
        JsonNode box = ok("GET", "/api/v1/operator/trace/boxes/" + code, "operator", null);
        assertThat(box).hasSize(2);
        assertThat(box.toString()).contains("Farm shop");
        assertThat(status("GET", "/api/v1/operator/trace/boxes/" + code, "bob", null))
                .isEqualTo(403);
        assertThat(status("GET", LOTS + lentils + "&lotNo=l-1", "bob", null)).isEqualTo(403);
    }

    @Test
    void workWithoutARecordedLotIsShownAsAGap() throws Exception {
        cookedAndPacked();
        clock.set(at(first, "08:00"));
        ok("GET", kitchenUrl + "/schedule?from=" + first + "&to=" + first, "bob", null);
        jdbcTemplate.update(
                "UPDATE fulfilment.batch SET production_date = ?, status = 'IN_PREPARATION' WHERE meal_id = ?"
                        + " AND service_date = ?",
                Date.valueOf(sunday),
                lunch,
                Date.valueOf(first.plusDays(1)));
        JsonNode trace = ok("GET", LOTS + lentils + "&lotNo=L-1", "operator", null);
        assertThat(trace.get("gaps")).hasSize(1);
    }

    @Test
    void aRecallStopsWhatIsNotDeliveredAndForbidsTheLot() throws Exception {
        cookedAndPacked();
        Map<String, Object> recall = Map.of("ingredientId", lentils, "lotNo", "L-1", "reason", "Stones");
        assertThat(status("POST", "/api/v1/operator/recalls", "bob", recall)).isEqualTo(403);
        JsonNode after = ok("POST", "/api/v1/operator/recalls", "operator", recall);
        assertThat(after.get("recalled").asBoolean()).isTrue();
        assertThat(meals("FAILED")).isEqualTo(1);
        assertThat(refundedCents()).isEqualTo(900);
        assertThat(boxes(sunday).at("/0/needsCheck").asBoolean()).isTrue();
        assertThat(status("POST", "/api/v1/operator/recalls", "operator", recall))
                .isEqualTo(409);

        UUID next = null;
        for (JsonNode batch : schedule(first)) {
            next = batch.get("name").asText().equals("Dal") ? uuid(batch, "id") : next;
        }
        String url = kitchenUrl + "/batches/" + next;
        ok("POST", url + "/start", "bob", null);
        HttpResponse<String> forbidden = call(
                "POST", url + "/lots", "bob", Map.of("ingredientId", lentils, "supplier", "Farm shop", "lotNo", "l-1"));
        assertThat(forbidden.statusCode()).isEqualTo(409);
        assertThat(forbidden.body()).contains("recalled");
    }

    @Test
    void aStoppedMealIsShownToTheDriverAndADeliveredOneToTheCustomer() throws Exception {
        String url = runOnTheWay();
        Map<String, Object> recall = Map.of("ingredientId", lentils, "lotNo", "L-1", "reason", "Stones");
        ok("POST", "/api/v1/operator/recalls", "operator", recall);
        assertThat(myRun("dave", courier, 0).at("/stops/0/note").asText()).contains("Take these out");
        JsonNode stop = myRun("dave", courier, 0).at("/stops/0");
        clock.set(at(first, "11:10"));
        String code = week("carol", first).at("/meals/1/handoverCode").asText();
        assertThat(hand(url, stop, code).statusCode()).isEqualTo(200);
        assertThat(meals("DELIVERED")).isEqualTo(1);
        ok(
                "POST",
                "/api/v1/operator/recalls",
                "operator",
                Map.of("ingredientId", ghee, "lotNo", "L-1", "reason", "Metal"));
        assertThat(mailer.await(email("carol"), "do not eat").text()).contains("Ghee rice", "Metal");
    }
}
