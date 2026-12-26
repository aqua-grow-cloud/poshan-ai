package com.poshanai.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** Addresses, postcodes and bank accounts by the rules of each country. France shares its postcodes with Germany. */
@TestPropertySource(
        properties = {
            "poshan.commercial.markets.IN.open=true",
            "poshan.commercial.markets.FR.name=France",
            "poshan.commercial.markets.FR.currency=EUR",
            "poshan.commercial.markets.FR.time-zone=Europe/Paris",
            "poshan.commercial.markets.FR.postcode-name=postcode",
            "poshan.commercial.markets.FR.postcode-pattern=[0-9]{5}",
            "poshan.commercial.markets.FR.postcode-example=75001",
            "poshan.commercial.markets.FR.address-form=STREET_AND_NUMBER",
            "poshan.commercial.markets.FR.bank-account=IBAN",
            "poshan.commercial.markets.FR.highest-price-cents=100000",
            "poshan.commercial.markets.FR.payment-notice=0h",
            "poshan.commercial.markets.FR.allergens.MILK=Milk",
            "poshan.commercial.markets.FR.vegetarian-mark=false",
            "poshan.commercial.markets.FR.eggs-vegetarian=true",
            "poshan.commercial.markets.FR.seller=Poshan France",
            "poshan.commercial.markets.FR.tax.name=VAT",
            "poshan.commercial.markets.FR.tax.rates=10",
            "poshan.commercial.markets.FR.tax.shares=VAT",
            "poshan.commercial.markets.FR.tax.year-start=JANUARY",
            "poshan.commercial.markets.FR.partner-tax-number.name=tax number",
            "poshan.commercial.markets.FR.partner-tax-number.pattern=.+",
            "poshan.commercial.markets.FR.legal.customer-terms=test",
            "poshan.commercial.markets.FR.legal.partner-terms=test",
            "poshan.commercial.markets.FR.legal.privacy=test",
            "poshan.commercial.markets.FR.company-details=Test company",
            "poshan.commercial.markets.FR.customer-care=Test care",
            "poshan.commercial.markets.FR.complaints-contact=Test contact",
            "poshan.commercial.markets.FR.open=true"
        })
class CountryRulesIT extends CommercialIntegrationTest {

    private static final String ADDRESSES = "/api/v1/me/addresses";

    private UUID hyderabad;

    @BeforeEach
    void anOpenAreaInIndia() throws Exception {
        hyderabad = areaIn("IN", "Hyderabad", "500001", "500034");
        openAnyway(hyderabad);
    }

    @Test
    void anIndianAddressHasAPinCodeAndAState() throws Exception {
        Map<String, Object> address = addressIn("IN", "500 034");
        JsonNode saved = ok("PUT", ADDRESSES, "alice", address);
        assertThat(saved.get("market").asText()).isEqualTo("IN");
        assertThat(saved.get("postcode").asText()).isEqualTo("500034");
        assertThat(saved.get("region").asText()).isEqualTo("Telangana");
        assertThat(saved.get("covered").asBoolean()).isTrue();
        assertThat(saved.get("lines").valueStream().map(JsonNode::asText))
                .containsExactly("Flat 4B, Lotus Residency", "Road 12, Banjara Hills", "Hyderabad, Telangana 500034");

        address.put("region", "Bavaria");
        assertThat(call("PUT", ADDRESSES, "alice", address).body()).contains("state");
        address.remove("region");
        assertThat(status("PUT", ADDRESSES, "alice", address)).isEqualTo(400);
        assertThat(call("PUT", ADDRESSES, "alice", addressIn("IN", "70173")).body())
                .contains("A PIN code in India looks like 500001.");
        assertThat(status("PUT", ADDRESSES, "alice", addressIn("US", "10001"))).isEqualTo(400);
    }

    @Test
    void theSamePostcodeCanBelongToAnAreaInEachCountry() throws Exception {
        UUID stuttgart = areaIn("DE", "Stuttgart", "70173");
        UUID vesoul = areaIn("FR", "Vesoul", "70173");
        openAnyway(stuttgart);

        assertThat(coverage("DE", "70173").at("/areaId").asText()).isEqualTo(stuttgart.toString());
        assertThat(coverage("FR", "70173").at("/covered").asBoolean()).isFalse();
        openAnyway(vesoul);
        assertThat(coverage("FR", "70173").at("/areaId").asText()).isEqualTo(vesoul.toString());
        assertThat(ok("PUT", ADDRESSES, "alice", addressIn("FR", "70173"))
                        .at("/market")
                        .asText())
                .isEqualTo("FR");
    }

    @Test
    void interestIsCountedAndAnsweredByCountry() throws Exception {
        coverage("FR", "10115");
        coverage("DE", "10115");
        coverage("DE", "10115");
        JsonNode demand = ok("GET", "/api/v1/operator/areas/demand", "operator", null);
        assertThat(demand).hasSize(2);
        assertThat(demand.at("/0/market").asText()).isEqualTo("DE");
        assertThat(demand.at("/0/requests").asInt()).isEqualTo(2);

        for (String market : List.of("DE", "FR")) {
            ok("POST", "/api/v1/coverage/requests", "alice", Map.of("market", market, "postcode", "10115"));
        }
        assertThat(count("SELECT count(*) FROM servicearea.opening_request")).isEqualTo(2);
        assertThat(get("/api/v1/coverage?postcode=10115").statusCode()).isEqualTo(400);
    }

    @Test
    void aVisitorSeesOnlyTheMealsAndPlansOfTheChosenCountry() throws Exception {
        UUID indian = approvedKitchen("carol", organisationIn("IN", "carol", "KITCHEN", "Indian"), "Old", "500001");
        UUID nutritionist = organisationIn("IN", "alice", "NUTRITIONIST", "Alice Nutrition");
        approve("alice", nutritionist, null, "NUTRITIONIST");
        UUID dal = meal("alice", nutritionist, "Dal", "LUNCH", 18_000, indian, ingredient("Test lentils", "VEGAN"));
        JsonNode plan = plan("alice", nutritionist, planBody("Indian week", Map.of("LUNCH", dal)));
        release("alice", "PLAN", uuid(plan, "id"), monday(2));

        assertThat(json(get("/api/v1/menu/meals?market=IN")).get("meals")).hasSize(1);
        assertThat(json(get("/api/v1/menu/meals?market=DE")).get("meals")).isEmpty();
        assertThat(json(get("/api/v1/menu/plans?market=IN&postcode=500001"))).hasSize(1);
        assertThat(json(get("/api/v1/menu/plans?market=DE"))).isEmpty();
        assertThat(get("/api/v1/menu/plans?market=US").statusCode()).isEqualTo(400);
        assertThat(get("/api/v1/menu/meals").statusCode()).isEqualTo(400);
    }

    @Test
    void anIndianPartnerIsPaidToAnAccountNumberAndIfsc() throws Exception {
        UUID organisation = organisationIn("IN", "alice", "NUTRITIONIST", "Alice");
        String path = "/api/v1/verifications/" + verificationOf("alice", organisation, null) + "/details";
        HttpResponse<String> saved = call("PUT", path, "alice", indianDetails());
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(saved.body())
                .contains("\"accountEnding\":\"7890\"", "\"bankCode\":\"SBIN0001234\"")
                .doesNotContain("001234567890");

        assertThat(call("PUT", path, "alice", details()).body()).contains("IFSC");
        assertThat(detailsWith(path, "bankCode", "SBIN1001234")).isEqualTo(400);
        assertThat(detailsWith(path, "bankCode", null)).isEqualTo(400);
        assertThat(detailsWith(path, "accountNumber", "12345")).isEqualTo(400);
        assertThat(detailsWith(path, "accountNumber", "ABC123456789")).isEqualTo(400);

        UUID german = organisationIn("DE", "bob", "NUTRITIONIST", "Bob");
        assertThat(call(
                                "PUT",
                                "/api/v1/verifications/" + verificationOf("bob", german, null) + "/details",
                                "bob",
                                indianDetails())
                        .body())
                .contains("IBAN");
    }

    @Test
    void anIndianKitchenShowsItsAddressInTheIndianForm() throws Exception {
        UUID kitchens = organisationIn("IN", "carol", "KITCHEN", "Indian");
        kitchen("carol", kitchens, "Old", "500001");
        assertThat(ok("GET", "/api/v1/organisations/" + kitchens + "/kitchens", "carol", null)
                        .at("/0/address")
                        .asText())
                .isEqualTo("Flat 4B, Lotus Residency, Road 12, Banjara Hills, Hyderabad, Telangana 500001");
    }

    @Test
    void anIndianPartnerStatesPanAndGstin() throws Exception {
        UUID organisation = organisationIn("IN", "alice", "NUTRITIONIST", "Alice");
        String path = "/api/v1/verifications/" + verificationOf("alice", organisation, null) + "/details";
        Map<String, Object> details = indianDetails();
        details.put("taxNumber", " aapfu 0939f ");
        details.put("salesTaxNumber", "36 aapfu0939f1zv");
        JsonNode saved = ok("PUT", path, "alice", details);
        assertThat(saved.get("taxNumber").asText()).isEqualTo("AAPFU0939F");
        assertThat(saved.get("salesTaxNumber").asText()).isEqualTo("36AAPFU0939F1ZV");

        details.put("salesTaxNumber", " ");
        assertThat(ok("PUT", path, "alice", details).get("salesTaxNumber").isNull())
                .as("small firms have no GSTIN")
                .isTrue();
        details.put("salesTaxNumber", "36AAPFU0939F1Z");
        assertThat(call("PUT", path, "alice", details).body()).contains("GSTIN");
        details.put("salesTaxNumber", "36AAAAA0000A1ZV");
        assertThat(call("PUT", path, "alice", details).body()).contains("GSTIN", "PAN");
        details.put("salesTaxNumber", null);
        details.put("taxNumber", "99/123/45678");
        assertThat(call("PUT", path, "alice", details).body()).contains("PAN");

        UUID german = organisationIn("DE", "bob", "NUTRITIONIST", "Bob");
        String germanPath = "/api/v1/verifications/" + verificationOf("bob", german, null) + "/details";
        Map<String, Object> germanDetails = details();
        germanDetails.put("salesTaxNumber", "36AAPFU0939F1ZV");
        JsonNode kept = ok("PUT", germanPath, "bob", germanDetails);
        assertThat(kept.get("taxNumber").asText()).isEqualTo("99/123/45678");
        assertThat(kept.get("salesTaxNumber").isNull()).isTrue();
    }

    @Test
    void aMealCarriesATaxRateOfItsCountry() throws Exception {
        UUID indian = approvedKitchen("carol", organisationIn("IN", "carol", "KITCHEN", "Indian"), "Old", "500001");
        UUID nutritionist = organisationIn("IN", "alice", "NUTRITIONIST", "Alice Nutrition");
        approve("alice", nutritionist, null, "NUTRITIONIST");
        UUID dal = meal("alice", nutritionist, "Dal", "LUNCH", 18_000, indian, ingredient("Test lentils", "VEGAN"));
        Map<String, Object> body = mealBody("LUNCH", 18_000, indian);
        HttpResponse<String> refused = call("PUT", "/api/v1/operator/meals/" + dal, "operator", body);
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("GST", "5 %", "18 %");
    }

    @Test
    void anIndianKitchenHasToStateItsFoodLicence() throws Exception {
        UUID indian = organisationIn("IN", "carol", "KITCHEN", "Indian");
        String path = "/api/v1/verifications/"
                + verificationOf("carol", indian, kitchen("carol", indian, "Old", "500001")) + "/details";
        Map<String, Object> details = indianDetails();
        details.put("foodLicence", "1001 2345 0001 23");
        assertThat(ok("PUT", path, "carol", details).get("foodLicence").asText())
                .isEqualTo("10012345000123");
        for (String wrong : new String[] {null, " ", "1001234500012", "1001234500012X"}) {
            details.put("foodLicence", wrong);
            HttpResponse<String> refused = call("PUT", path, "carol", details);
            assertThat(refused.statusCode()).as(wrong).isEqualTo(400);
            assertThat(refused.body()).contains("FSSAI licence number", "14 digits");
        }

        UUID stuttgart = areaIn("DE", "Stuttgart", "70173");
        openAnyway(stuttgart);
        UUID german = organisationIn("DE", "bob", "KITCHEN", "German");
        UUID verification = verificationOf("bob", german, kitchen("bob", german, "Neu", "70173"));
        assertThat(ok("PUT", "/api/v1/verifications/" + verification + "/details", "bob", details())
                        .get("foodLicence")
                        .isNull())
                .isTrue();
    }

    @Test
    void eggIsVegetarianInGermanyButNotInIndia() throws Exception {
        areaIn("DE", "Stuttgart", "70173");
        UUID egg = ingredient("Test egg", "VEGETARIAN", "EGGS");
        UUID curd = ingredient("Test curd", "VEGETARIAN", "MILK");
        for (String market : List.of("DE", "IN")) {
            boolean india = market.equals("IN");
            String author = india ? "alice" : "bob";
            UUID kitchen = approvedKitchen(
                    "carol", organisationIn(market, "carol", "KITCHEN", market), market, india ? "500001" : "70173");
            UUID nutritionist = organisationIn(market, author, "NUTRITIONIST", market);
            approve(author, nutritionist, null, "NUTRITIONIST");
            UUID curry = meal(author, nutritionist, "Egg curry", "LUNCH", 9_00, kitchen, egg);
            meal(author, nutritionist, "Curd", "LUNCH", 9_00, kitchen, curd);

            JsonNode found = json(get("/api/v1/menu/meals?diet=VEGETARIAN&market=" + market));
            assertThat(found.get("meals")).as(market).hasSize(india ? 1 : 2);
            assertThat(json(get("/api/v1/menu/meals/" + curry)).get("diets")).hasSize(india ? 0 : 1);

            Map<String, Object> plan = planBody("Vegetarian week", Map.of("LUNCH", curry));
            plan.put("diet", "VEGETARIAN");
            HttpResponse<String> saved = call("POST", "/api/v1/organisations/" + nutritionist + "/plans", author, plan);
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(india ? 409 : 201);
            if (india) {
                assertThat(saved.body()).contains("Test egg");
            }
        }
    }

    private JsonNode coverage(String market, String postcode) throws Exception {
        return json(get("/api/v1/coverage?market=" + market + "&postcode=" + postcode));
    }

    private int detailsWith(String path, String field, String value) throws Exception {
        Map<String, Object> details = indianDetails();
        details.put(field, value);
        return status("PUT", path, "alice", details);
    }
}
