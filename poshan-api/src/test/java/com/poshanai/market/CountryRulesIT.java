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

    private JsonNode coverage(String market, String postcode) throws Exception {
        return json(get("/api/v1/coverage?market=" + market + "&postcode=" + postcode));
    }

    private int detailsWith(String path, String field, String value) throws Exception {
        Map<String, Object> details = indianDetails();
        details.put(field, value);
        return status("PUT", path, "alice", details);
    }
}
