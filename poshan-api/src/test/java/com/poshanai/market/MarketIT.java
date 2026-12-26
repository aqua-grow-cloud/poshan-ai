package com.poshanai.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Two countries on one installation: what belongs to a market, and that nothing of one reaches the other. */
class MarketIT extends CommercialIntegrationTest {

    private static final String AREAS = "/api/v1/operator/areas";
    private static final String MEALS = "/api/v1/operator/meals";

    @Test
    void everybodySeesTheConfiguredMarkets() throws Exception {
        JsonNode markets = json(get("/api/v1/markets"));
        assertThat(markets).hasSize(2);
        assertThat(markets.at("/0/code").asText()).isEqualTo("DE");
        assertThat(markets.at("/0/currency").asText()).isEqualTo("EUR");
        assertThat(markets.at("/1/code").asText()).isEqualTo("IN");
        assertThat(markets.at("/1/currency").asText()).isEqualTo("INR");
        assertThat(markets.at("/1/timeZone").asText()).isEqualTo("Asia/Kolkata");
        assertThat(markets.at("/1/open").asBoolean()).isFalse();
        assertThat(markets.at("/0/addressForm").asText()).isEqualTo("STREET_AND_NUMBER");
        assertThat(markets.at("/0/regions")).isEmpty();
        assertThat(markets.at("/0/bankAccount").asText()).isEqualTo("IBAN");
        assertThat(markets.at("/1/postcodeName").asText()).isEqualTo("PIN code");
        assertThat(markets.at("/1/regions")).hasSize(36);
        assertThat(markets.at("/1/bankAccount").asText()).isEqualTo("ACCOUNT_AND_IFSC");
        assertThat(markets.at("/0/foodLicence").isNull()).isTrue();
        assertThat(markets.at("/0/vegetarianMark").asBoolean()).isFalse();
        assertThat(markets.at("/0/allergens")).hasSize(14);
        assertThat(markets.at("/1/foodLicence/label").asText()).isEqualTo("FSSAI Lic. No.");
        assertThat(markets.at("/1/foodLicence/own").isNull()).isTrue();
        assertThat(markets.at("/1/vegetarianMark").asBoolean()).isTrue();
        assertThat(markets.at("/1/allergens")).hasSize(9);
        assertThat(markets.at("/1/allergens/SOYBEANS").asText()).isEqualTo("Soy");
    }

    @Test
    void anAreaTakesThePostcodesAndTheTimeOfItsMarket() throws Exception {
        areaIn("IN", "Hyderabad", "500001");
        JsonNode area = ok("GET", AREAS, "operator", null).get(0);
        assertThat(area.get("market").asText()).isEqualTo("IN");
        assertThat(area.get("timeZone").asText()).isEqualTo("Asia/Kolkata");

        assertThat(newArea("IN", "70173").body()).contains("India", "500001");
        assertThat(newArea("DE", "500002").body()).contains("Germany", "70173");
        assertThat(newArea("FR", "75001").statusCode()).isEqualTo(400);
        assertThat(status("PUT", AREAS + "/" + uuid(area, "id") + "/postcodes", "operator", postcodes("70173")))
                .isEqualTo(400);
        ok("PUT", AREAS + "/" + uuid(area, "id") + "/postcodes", "operator", postcodes("500001", "500003"));
    }

    @Test
    void nobodyIsDeliveredToWhileTheMarketIsClosed() throws Exception {
        UUID area = areaIn("IN", "Hyderabad", "500001");
        HttpResponse<String> refused = call("POST", AREAS + "/" + area + "/open", "operator", null);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("India is not open");

        openAnyway(area);
        assertThat(get("/api/v1/coverage?market=IN&postcode=500001").body()).contains("\"covered\":false");
    }

    @Test
    void aPartnerWorksOnlyInItsOwnMarket() throws Exception {
        UUID stuttgart = area("Stuttgart", "70173");
        UUID hyderabad = areaIn("IN", "Hyderabad", "500001");
        UUID kitchens = organisationIn("IN", "alice", "KITCHEN", "Kitchens");
        assertThat(ok("GET", "/api/v1/organisations", "alice", null)
                        .at("/0/market")
                        .asText())
                .isEqualTo("IN");
        kitchen("alice", kitchens, "Here", "500001");
        assertThat(kitchenIn(kitchens, "70173")).isEqualTo(400); // Served, but no PIN code.
        assertThat(kitchenIn(kitchens, "560001")).isEqualTo(409); // A PIN code, but not served.

        UUID couriers = organisationIn("IN", "bob", "DELIVERY", "Bikes");
        availableAlways("bob", couriers, hyderabad);
        assertThat(status(
                        "PUT",
                        "/api/v1/organisations/" + couriers + "/availability",
                        "bob",
                        Map.of(
                                "slots",
                                List.of(Map.of("areaId", stuttgart, "window", "MORNING", "weekday", "MONDAY")))))
                .isEqualTo(400);
        assertThat(status(
                        "POST",
                        "/api/v1/organisations",
                        "alice",
                        Map.of("market", "FR", "type", "KITCHEN", "name", "Paris")))
                .isEqualTo(400);
        assertThat(status("POST", "/api/v1/organisations", "alice", Map.of("type", "KITCHEN", "name", "Nowhere")))
                .isEqualTo(400);
    }

    @Test
    void aMealIsSoldInOneMarketAndCookedThere() throws Exception {
        area("Stuttgart", "70173");
        areaIn("IN", "Hyderabad", "500001");
        UUID german = approvedKitchen("bob", organisation("bob", "KITCHEN", "German"), "West", "70173");
        UUID indian = approvedKitchen("carol", organisationIn("IN", "carol", "KITCHEN", "Indian"), "Old", "500001");
        UUID nutritionist = approvedOrganisation("alice", "NUTRITIONIST", "Alice Nutrition");
        UUID recipe = uuid(
                publishedRecipe("alice", nutritionist, recipeBody("Dal", "LUNCH", ingredient("Test lentils", "VEGAN"))),
                "recipeId");

        assertThat(status("POST", MEALS, "operator", meal(recipe, "IN", german)))
                .isEqualTo(400);
        assertThat(sellableIn()).containsExactly("DE", "IN");
        JsonNode meal = ok("POST", MEALS, "operator", meal(recipe, "IN", indian));
        assertThat(meal.get("market").asText()).isEqualTo("IN");
        assertThat(sellableIn()).containsExactly("DE");
        assertThat(status("PUT", MEALS + "/" + uuid(meal, "mealId"), "operator", mealBody("LUNCH", 900, german)))
                .isEqualTo(400);

        ok("POST", MEALS, "operator", meal(recipe, "DE", german));
        assertThat(ok("GET", MEALS + "/recipes", "operator", null)).isEmpty();
    }

    @Test
    void everyMarketHasItsOwnHighestPrice() throws Exception {
        area("Stuttgart", "70173");
        areaIn("IN", "Hyderabad", "500001");
        UUID bobs = organisation("bob", "KITCHEN", "German");
        UUID german = approvedKitchen("bob", bobs, "West", "70173");
        UUID carols = organisationIn("IN", "carol", "KITCHEN", "Indian");
        UUID indian = approvedKitchen("carol", carols, "Old", "500001");
        UUID nutritionist = approvedOrganisation("alice", "NUTRITIONIST", "Alice Nutrition");
        UUID lentils = ingredient("Test lentils", "VEGAN");
        UUID recipe = uuid(publishedRecipe("alice", nutritionist, recipeBody("Dal", "LUNCH", lentils)), "recipeId");
        Map<String, Object> dear = mealBody("LUNCH", 150_000, german);
        assertThat(call("POST", MEALS, "operator", Map.of("recipeId", recipe, "market", "DE", "meal", dear))
                        .body())
                .contains("at most €1000.00");
        dear = mealBody("LUNCH", 150_000, indian);
        dear.put("taxPercent", 5);
        ok("POST", MEALS, "operator", Map.of("recipeId", recipe, "market", "IN", "meal", dear));

        permit("operator", "FINANCE");
        assertThat(rate(bobs, 150_000)).isEqualTo(400);
        assertThat(rate(carols, 150_000)).isEqualTo(200);
        assertThat(rate(carols, 1_000_001)).isEqualTo(400);
    }

    private int rate(UUID organisation, int cents) throws Exception {
        return status(
                "POST",
                "/api/v1/operator/organisations/" + organisation + "/rates",
                "operator",
                Map.of("kind", "PORTION_COOKED", "amountCents", cents, "validFrom", "2026-01-01"));
    }

    @Test
    void aPlanContainsOnlyMealsOfItsNutritionistsMarket() throws Exception {
        areaIn("IN", "Hyderabad", "500001");
        UUID indian = approvedKitchen("carol", organisationIn("IN", "carol", "KITCHEN", "Indian"), "Old", "500001");
        UUID nutritionist = approvedOrganisation("alice", "NUTRITIONIST", "Alice Nutrition");
        UUID dal = meal("alice", nutritionist, "Dal", "LUNCH", 18_000, indian, ingredient("Test lentils", "VEGAN"));

        String mine = "/api/v1/organisations/" + nutritionist;
        assertThat(status("POST", mine + "/plans", "alice", planBody("Mixed", Map.of("LUNCH", dal))))
                .isEqualTo(400);
        assertThat(ok("GET", mine + "/plans/meals", "alice", null)).isEmpty();
    }

    private HttpResponse<String> newArea(String market, String postcode) throws Exception {
        return call(
                "POST",
                AREAS,
                "operator",
                Map.of("name", "New " + postcode, "market", market, "postcodes", List.of(postcode)));
    }

    private static Map<String, Object> postcodes(String... postcodes) {
        return Map.of("postcodes", List.of(postcodes));
    }

    private int kitchenIn(UUID organisationId, String postcode) throws Exception {
        Map<String, Object> kitchen = place("IN", postcode);
        kitchen.putAll(Map.of("name", "There", "phone", "+91 98480 22338", "allergens", List.of()));
        return status("POST", "/api/v1/organisations/" + organisationId + "/kitchens", "alice", kitchen);
    }

    private List<String> sellableIn() throws Exception {
        return ok("GET", MEALS + "/recipes", "operator", null)
                .at("/0/markets")
                .valueStream()
                .map(JsonNode::asText)
                .toList();
    }

    private static Map<String, Object> meal(UUID recipeId, String market, UUID kitchen) {
        Map<String, Object> body = mealBody("LUNCH", 18_000, kitchen);
        body.put("taxPercent", market.equals("IN") ? 5 : 7);
        return Map.of("recipeId", recipeId, "market", market, "meal", body);
    }
}
