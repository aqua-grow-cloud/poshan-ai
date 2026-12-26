package com.poshanai.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Food wishes: the web app has to know whether somebody has answered at all, or has no wishes. */
class DietaryProfileIT extends CommercialIntegrationTest {

    private static final String PROFILE = "/api/v1/me/dietary-profile";

    @Test
    void aProfileSavedWithoutWishesDiffersFromNone() throws Exception {
        assertThat(ok("GET", PROFILE, "alice", null).get("saved").asBoolean()).isFalse();

        ok(
                "PUT",
                PROFILE,
                "alice",
                Map.of("excludedIngredientIds", List.of(), "cuisines", List.of(), "goals", List.of()));

        assertThat(ok("GET", PROFILE, "alice", null).get("saved").asBoolean()).isTrue();
        assertThat(ok("GET", PROFILE, "bob", null).get("saved").asBoolean()).isFalse();
    }
}
