package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.fulfilment.internal.Allocator;
import com.poshanai.support.FulfilmentIntegrationTest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

class AllocationIT extends FulfilmentIntegrationTest {

    @Autowired
    private Allocator allocator;

    private UUID secondKitchen(String... diets) throws Exception {
        UUID other = approvedKitchen("bob", kitchenOrganisation, "Second Kitchen", "70173");
        kitchenCanCook("bob", other, 100, diets);
        for (UUID meal : List.of(lunch, dinner)) {
            jdbcTemplate.update("INSERT INTO offering.meal_kitchen (meal_id, kitchen_id) VALUES (?, ?)", meal, other);
        }
        return other;
    }

    @Test
    void demandIsFrozenBeforeKitchensAreChosen() throws Exception {
        workAt(first.minusDays(4), "17:59");
        assertThat(allocation().get("batches")).isEmpty();
        allocate();
        fulfilmentCycle.run();
        JsonNode allocation = allocation();
        assertThat(allocation.get("confirmedPortions").asInt()).isEqualTo(10);
        assertThat(allocation.get("allocatedPortions").asInt()).isEqualTo(10);
        assertThat(allocation.get("openPortions").asInt()).isZero();
        assertThat(allocation.get("batches")).hasSize(10);
        assertThat(allocation.at("/batches/0/status").asText()).isEqualTo("PLANNED");
        // The kitchen knows nothing until the operator has confirmed.
        assertThat(proposals("bob", kitchen)).isEmpty();
        assertThat(week("carol", first).at("/meals/0/status").asText()).isEqualTo("SCHEDULED");
        confirmAllocation();
        JsonNode proposals = proposals("bob", kitchen);
        assertThat(proposals).hasSize(10);
        assertThat(proposals.at("/0/payCents").asInt()).isEqualTo(400);
        assertThat(proposals.at("/0/respondBy").asText())
                .isEqualTo(at(first.minusDays(3), "12:00").toString());
        mailer.await(email("bob"), "New work");
        assertThat(week("carol", first).at("/meals/0/kitchen").isNull()).isTrue();
        acceptAll("bob", kitchen);
        assertThat(week("carol", first).at("/meals/0/kitchen").asText()).isEqualTo("Bob Kitchen");
    }

    @Test
    void aKitchenThatBreaksAHardRuleIsNeverChosenNotEvenByAnOperator() throws Exception {
        UUID other = secondKitchen("VEGETARIAN");
        allocate();
        for (JsonNode batch : allocation().get("batches")) {
            if (batch.get("name").asText().equals("Dal")) {
                assertThat(uuid(batch, "kitchenId")).isEqualTo(kitchen);
                HttpResponse<String> move = call(
                        "POST",
                        "/api/v1/operator/batches/" + uuid(batch, "id") + "/move",
                        "operator",
                        Map.of("kitchenId", other, "reason", "I want to"));
                assertThat(move.statusCode()).isEqualTo(409);
                assertThat(move.body()).contains("cannot cook vegan");
                JsonNode options =
                        ok("GET", "/api/v1/operator/batches/" + uuid(batch, "id") + "/kitchens", "operator", null);
                assertThat(options.toString()).contains("cannot cook vegan");
            }
        }
    }

    @Test
    void anOperatorMovesWorkWithinTheRules() throws Exception {
        UUID other = secondKitchen("VEGAN", "VEGETARIAN");
        allocate();
        JsonNode batch = allocation().at("/batches/0");
        UUID target = uuid(batch, "kitchenId").equals(kitchen) ? other : kitchen;
        String url = "/api/v1/operator/batches/" + uuid(batch, "id") + "/move";
        assertThat(status("POST", url, "bob", Map.of("kitchenId", target, "reason", "x")))
                .isEqualTo(403);
        JsonNode moved = ok("POST", url, "operator", Map.of("kitchenId", target, "reason", "Shorter way"));
        assertThat(moved.get("allocatedPortions").asInt()).isEqualTo(10);
        assertThat(moved.get("batches")).hasSize(11);
        assertThat(moved.toString()).contains("Moved: Shorter way");
    }

    @Test
    void mealsOfOneCustomerAndDayStayTogether() throws Exception {
        secondKitchen("VEGAN", "VEGETARIAN");
        allocate();
        assertThat(count("SELECT count(*) FROM (SELECT service_date FROM fulfilment.batch GROUP BY service_date"
                        + " HAVING count(DISTINCT kitchen_id) > 1) split"))
                .isZero();
    }

    @Test
    void withoutAKitchenTheFailedRuleIsShownAndTheMealIsRefundedInTheEnd() throws Exception {
        kitchenCanCook("bob", kitchen, 100, "VEGAN");
        jdbcTemplate.update("DELETE FROM offering.meal_kitchen WHERE meal_id = ?", dinner);
        allocate();
        JsonNode allocation = allocation();
        assertThat(allocation.get("allocatedPortions").asInt()
                        + allocation.get("openPortions").asInt())
                .isEqualTo(allocation.get("confirmedPortions").asInt());
        assertThat(allocation.get("openPortions").asInt()).isEqualTo(5);
        JsonNode open = cases();
        assertThat(open).hasSize(5);
        assertThat(open.at("/0/cause").asText()).contains("is not one of the kitchens for this meal");
        assertThat(open.at("/0/minutesLeft").asLong()).isEqualTo(42 * 60);
        assertThat(status(
                        "POST", caseUrl(open.get(0)) + "/closing", "operator", Map.of("outcome", "OK", "reason", "x")))
                .isEqualTo(409);
        confirmAllocation();
        acceptAll("bob", kitchen);

        workAt(first.minusDays(2), "12:00");
        assertThat(meals("CANCELLED")).isEqualTo(5);
        assertThat(refundedCents()).isEqualTo(5 * 1100);
        assertThat(cases()).isEmpty();
        mailer.await(email("carol"), "will not come");
        fulfilmentCycle.run();
        assertThat(refundedCents()).isEqualTo(5 * 1100);
    }

    @Test
    void capacityMinusTheBufferIsNeverPromisedTwice() throws Exception {
        kitchenCanCook("bob", kitchen, 2, "VEGAN", "VEGETARIAN");
        allocate();
        // Two portions minus the buffer leave one: each day gets one meal, the other has no kitchen.
        assertThat(allocation().get("allocatedPortions").asInt()).isEqualTo(5);
        assertThat(cases().at("/0/cause").asText()).contains("has room for only 0 more portions");
    }

    @Test
    void simultaneousRunsPlaceEveryPortionOnce() throws Exception {
        clock.set(at(first.minusDays(4), "18:00"));
        try (ExecutorService threads = Executors.newFixedThreadPool(4)) {
            List<Future<?>> runs = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                runs.add(threads.submit(() -> allocator.allocate(area, first)));
            }
            for (Future<?> run : runs) {
                run.get();
            }
        }
        assertThat(count("SELECT sum(portions) FROM fulfilment.batch")).isEqualTo(10);
        assertThat(count("SELECT count(*) FROM fulfilment.batch_meal")).isEqualTo(10);
    }

    @Test
    void aNewCustomerIsRefusedWhenTheKitchensAreFull() throws Exception {
        kitchenCanCook("bob", kitchen, 3, "VEGAN", "VEGETARIAN");
        customer("dave");
        Map<String, Object> order = order();
        order.put("startWeek", first.plusWeeks(1).toString());
        order.put("portions", 2);
        HttpResponse<String> response = trySubscribe("dave", order, 20_000, "card");
        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("full");
    }

    @Test
    void theOperatorSeesWhichKitchenCanTakeAnUrgentCase() throws Exception {
        kitchenCanCook("bob", kitchen, 100, "VEGAN");
        jdbcTemplate.update("DELETE FROM offering.meal_kitchen WHERE meal_id = ?", dinner);
        allocate();
        String url = caseUrl(cases().get(0));
        assertThat(uuid(cases().get(0), "areaId")).isEqualTo(area);

        JsonNode options = ok("GET", url + "/kitchens", "operator", null);
        assertThat(options).hasSize(1);
        assertThat(uuid(options.get(0), "kitchenId")).isEqualTo(kitchen);
        assertThat(options.at("/0/brokenRules").toString()).contains("is not one of the kitchens for this meal");

        jdbcTemplate.update("INSERT INTO offering.meal_kitchen (meal_id, kitchen_id) VALUES (?, ?)", dinner, kitchen);
        options = ok("GET", url + "/kitchens", "operator", null);
        assertThat(options.at("/0/brokenRules")).isEmpty();
        assertThat(options.at("/0/freePortions").asInt()).isPositive();
        ok("POST", url + "/reassignment", "operator", Map.of("kitchenId", kitchen, "reason", "It can after all"));
        assertThat(ok("GET", url, "operator", null).at("/summary/meals").asInt())
                .isEqualTo(1);
        assertThat(status("GET", url + "/kitchens", "bob", null)).isEqualTo(403);
    }
}
