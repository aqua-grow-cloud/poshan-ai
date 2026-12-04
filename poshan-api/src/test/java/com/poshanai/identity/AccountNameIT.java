package com.poshanai.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.identity.internal.KeycloakAdminClient;
import com.poshanai.support.IntegrationTest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Renaming goes through the real Keycloak. Each test makes its own login: the shared test users keep their names
 * for the other tests.
 */
class AccountNameIT extends IntegrationTest {

    private static final String ME = "/api/v1/me";
    private static final String PASSWORD = "Name-test-pass-1";

    @Autowired
    private KeycloakAdminClient keycloakAdminClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void aPersonChangesTheirNameInKeycloakAndInTheApplication() throws Exception {
        String email = newLogin();
        String token = accessToken(REALM, email, PASSWORD);
        assertThat(getWithBearer(ME, token).statusCode()).isEqualTo(200);

        HttpResponse<String> response =
                sendWithBearer("PATCH", ME, token, "{\"firstName\":\" Priya \",\"lastName\":\"Rao\"}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(json(response).get("displayName").asText()).isEqualTo("Priya Rao");
        // A token issued afterwards carries the new name: Keycloak has it, and the login still works.
        String fresh = accessToken(REALM, email, PASSWORD);
        assertThat(json(getWithBearer(ME, fresh)).get("displayName").asText()).isEqualTo("Priya Rao");
        assertThat(json(getWithBearer(ME, fresh)).get("email").asText()).isEqualTo(email);
    }

    @Test
    void theChangeIsAuditedWithoutTheName() throws Exception {
        String email = newLogin();
        String token = accessToken(REALM, email, PASSWORD);
        sendWithBearer("PATCH", ME, token, "{\"firstName\":\"Secret\",\"lastName\":\"Surname\"}");

        var events = jdbcTemplate.queryForList("""
                SELECT e.metadata::text FROM audit.audit_event e
                JOIN identity.user_account u ON u.id = e.actor_user_id
                WHERE e.action = 'ACCOUNT_NAME_CHANGED' AND lower(u.email) = ?
                """, String.class, email);
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).doesNotContain("Secret", "Surname");
    }

    @Test
    void onlyTheCallersOwnAccountChanges() throws Exception {
        String email = newLogin();
        String token = accessToken(REALM, email, PASSWORD);
        sendWithBearer("PATCH", ME, token, "{\"firstName\":\"Priya\",\"lastName\":\"Rao\"}");

        String alice = accessToken(REALM, "alice", "alice-test-only");
        assertThat(json(getWithBearer(ME, alice)).get("displayName").asText()).isEqualTo("Alice Example");
    }

    @Test
    void emptyOrTooLongNamesAndMissingCredentialsAreRefused() throws Exception {
        String token = accessToken(REALM, newLogin(), PASSWORD);
        String tooLong = "x".repeat(101);

        assertThat(sendWithBearer("PATCH", ME, token, "{\"firstName\":\"\",\"lastName\":\"Rao\"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(sendWithBearer("PATCH", ME, token, "{\"firstName\":\"Priya\",\"lastName\":\"   \"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(sendWithBearer("PATCH", ME, token, "{\"firstName\":\"" + tooLong + "\",\"lastName\":\"Rao\"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(sendWithBearer("PATCH", ME, "not-a-token", "{\"firstName\":\"A\",\"lastName\":\"B\"}")
                        .statusCode())
                .isEqualTo(401);
    }

    private String newLogin() {
        String email = "rename-" + UUID.randomUUID() + "@poshan.test";
        keycloakAdminClient.createUser(email, "Old", "Name", PASSWORD);
        return email;
    }

    private JsonNode json(HttpResponse<String> response) {
        return jsonMapper.readTree(response.body());
    }
}
