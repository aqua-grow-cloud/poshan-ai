package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CommercialEnabledIT extends CommercialIntegrationTest {

    @Test
    void anybodyCanSeeThatTheServiceIsSwitchedOn() throws Exception {
        assertThat(json(get("/api/v1/version")).get("commercial").asBoolean()).isTrue();
    }

    @Test
    void whereNoMoneyMovesTheServiceSaysThatItIsABeta() throws Exception {
        assertThat(json(get("/api/v1/version")).get("beta").asBoolean()).isTrue();
    }

    @Test
    void aSignedInPersonSeesWhetherTheirEmailIsConfirmed() throws Exception {
        assertThat(ok("GET", "/api/v1/me", "alice", null).get("emailVerified").asBoolean())
                .isTrue();

        jdbcTemplate.update(
                "UPDATE identity.user_account SET email_verified_at = NULL WHERE email = ?", email("alice"));

        JsonNode me = ok("GET", "/api/v1/me", "alice", null);
        assertThat(me.has("emailVerified")).isTrue();
        assertThat(me.get("emailVerified").asBoolean()).isFalse();
    }
}
