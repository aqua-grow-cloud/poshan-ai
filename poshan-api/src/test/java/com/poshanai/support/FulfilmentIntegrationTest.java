package com.poshanai.support;

import com.poshanai.fulfilment.FulfilmentCycle;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Carol has paid for lunch and dinner from Monday to Friday; the kitchens have not been asked yet. */
public abstract class FulfilmentIntegrationTest extends OrderingIntegrationTest {

    @Autowired
    protected FulfilmentCycle fulfilmentCycle;

    protected String kitchenUrl;

    @BeforeEach
    void paidWeek() throws Exception {
        kitchenUrl = "/api/v1/kitchens/" + kitchen;
        ok("POST", "/api/v1/organisations/" + kitchenOrganisation + "/hygiene-confirmation", "bob", null);
        customer("carol");
        subscribe("carol", "card");
        goTo(DayOfWeek.THURSDAY, "12:00");
    }

    protected void workAt(LocalDate day, String time) {
        clock.set(at(day, time));
        fulfilmentCycle.run();
    }

    /** Thursday evening: the number of meals is final and kitchens are chosen. */
    protected void allocate() {
        workAt(first.minusDays(4), "18:00");
    }

    protected String allocationUrl() {
        return "/api/v1/operator/areas/" + area + "/allocation/" + first;
    }

    protected JsonNode allocation() throws Exception {
        return ok("GET", allocationUrl(), "operator", null);
    }

    protected void confirmAllocation() throws Exception {
        ok("POST", allocationUrl() + "/confirmation", "operator", null);
    }

    protected JsonNode proposals(String user, UUID kitchenId) throws Exception {
        return ok("GET", "/api/v1/kitchens/" + kitchenId + "/proposals", user, null);
    }

    protected void acceptAll(String user, UUID kitchenId) throws Exception {
        for (JsonNode proposal : proposals(user, kitchenId)) {
            ok(
                    "POST",
                    "/api/v1/kitchens/" + kitchenId + "/batches/" + uuid(proposal, "id") + "/acceptance",
                    user,
                    Map.of());
        }
    }

    /** Everything is accepted by bob's kitchen. */
    protected void acceptedByBob() throws Exception {
        allocate();
        confirmAllocation();
        acceptAll("bob", kitchen);
    }

    protected JsonNode schedule(LocalDate productionDate) throws Exception {
        return ok("GET", kitchenUrl + "/schedule?from=" + productionDate + "&to=" + productionDate, "bob", null);
    }

    protected JsonNode boxes(LocalDate productionDate) throws Exception {
        return ok("GET", kitchenUrl + "/boxes?productionDate=" + productionDate, "bob", null);
    }

    protected void cook(LocalDate productionDate) throws Exception {
        for (JsonNode batch : schedule(productionDate)) {
            String url = kitchenUrl + "/batches/" + uuid(batch, "id");
            ok("POST", url + "/start", "bob", null);
            for (JsonNode need : batch.get("needs")) {
                ok(
                        "POST",
                        url + "/lots",
                        "bob",
                        Map.of("ingredientId", uuid(need, "ingredientId"), "supplier", "Farm shop", "lotNo", "L-1"));
            }
            ok("POST", url + "/temperatures", "bob", Map.of("coreCelsius", 80, "chilledCelsius", 4));
        }
    }

    protected void pack(LocalDate productionDate) throws Exception {
        for (JsonNode box : boxes(productionDate)) {
            String url = kitchenUrl + "/boxes/" + box.get("code").asText();
            for (JsonNode meal : box.get("meals")) {
                ok(
                        "POST",
                        url + "/meals",
                        "bob",
                        Map.of("mealCode", meal.get("code").asText()));
            }
            ok("POST", url + "/completion", "bob", checklist());
        }
    }

    protected static Map<String, Object> checklist() {
        return Map.of("celsius", 4, "labelled", true, "sealed", true);
    }

    protected int meals(String status) {
        return count("SELECT count(*) FROM ordering.customer_meal WHERE status = ?", status);
    }

    protected int refundedCents() {
        return count("SELECT coalesce(sum(refunded_cents), 0) FROM payment.charge");
    }

    protected HttpResponse<String> problem(UUID batch, String query) throws Exception {
        return uploadTo(
                "bob", kitchenUrl + "/batches/" + batch + "/problem?note=Help&" + query, "application/pdf", PDF);
    }

    protected JsonNode cases() throws Exception {
        return ok("GET", "/api/v1/operator/cases", "operator", null);
    }

    protected String caseUrl(JsonNode summary) {
        return "/api/v1/operator/cases/" + uuid(summary, "id");
    }
}
