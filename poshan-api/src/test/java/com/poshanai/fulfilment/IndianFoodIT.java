package com.poshanai.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.FulfilmentIntegrationTest;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** What India asks for on a label, and what it means by vegetarian. */
@TestPropertySource(properties = "poshan.commercial.markets.IN.open=true")
class IndianFoodIT extends FulfilmentIntegrationTest {

    @Override
    protected String market() {
        return "IN";
    }

    @Override
    protected String postcode() {
        return "500001";
    }

    @Override
    protected ZoneId zone() {
        return ZoneId.of("Asia/Kolkata");
    }

    @Test
    void theLabelCarriesTheKitchensLicenceAndWhatEachMealIs() throws Exception {
        acceptedByBob();
        JsonNode label = label();
        assertThat(label.get("kitchenLicence").asText()).isEqualTo("10012345000123");
        assertThat(meal(label, "Dal").get("diets").toString()).contains("VEGETARIAN", "VEGAN");
        assertThat(meal(label, "Ghee rice").get("diets").toString()).isEqualTo("[\"VEGETARIAN\"]");
    }

    @Test
    void aMealIsNoLongerVegetarianOnceEggIsInIt() throws Exception {
        acceptedByBob();
        replaceLentilsByEgg();
        assertThat(meal(label(), "Dal").get("diets")).isEmpty();
        assertThat(meal(label(), "Ghee rice").get("diets")).hasSize(1);
    }

    @Test
    void aVegetarianDoesNotGetTheEggThatReplacesAnotherIngredient() throws Exception {
        ok("PUT", "/api/v1/me/dietary-profile", "carol", wishes("VEGETARIAN"));
        acceptedByBob();
        replaceLentilsByEgg();
        for (JsonNode meal : label().get("meals")) {
            assertThat(meal.get("name").asText()).isNotEqualTo("Dal");
        }
        assertThat(refundedCents()).isPositive();
    }

    private void replaceLentilsByEgg() throws Exception {
        UUID egg = ingredient("Test egg", "VEGETARIAN", "EGGS");
        for (JsonNode batch : schedule(first.minusDays(1))) {
            if (batch.get("name").asText().equals("Dal")) {
                problem(
                        uuid(batch, "id"),
                        "reason=INGREDIENT&portions=1&replaceId=" + lentils + "&substituteId=" + egg);
            }
        }
        ok("POST", caseUrl(cases().get(0)) + "/substitute-approval", "operator", null);
    }

    private JsonNode label() throws Exception {
        String code = boxes(first.minusDays(1)).at("/0/code").asText();
        return ok("GET", kitchenUrl + "/boxes/" + code + "/label", "bob", null);
    }

    private static JsonNode meal(JsonNode label, String name) {
        for (JsonNode meal : label.get("meals")) {
            if (meal.get("name").asText().equals(name)) {
                return meal;
            }
        }
        throw new AssertionError("no " + name);
    }
}
