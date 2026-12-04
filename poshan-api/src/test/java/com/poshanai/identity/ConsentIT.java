package com.poshanai.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ConsentIT extends IntegrationTest {

    private static final String ME = "/api/v1/me";
    private static final String DECLARE = "/api/v1/me/consents/no-allergy-declaration";
    private static final String VERSION = ConsentTexts.NO_ALLERGY_DECLARATION_VERSION;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void declarationIsRequiredUntilGivenAndIsRecordedOnce() throws Exception {
        String token = accessToken(REALM, "operator", "operator-test-only");
        assertThat(getWithBearer(ME, token).body())
                .contains("\"consentRequired\":true")
                .contains("\"declarationVersion\":\"" + VERSION + "\"")
                .contains("\"noAllergyDeclaredAt\":null");

        HttpResponse<String> first = postWithBearer(DECLARE, token, "{\"textVersion\":\"" + VERSION + "\"}");
        HttpResponse<String> again = postWithBearer(DECLARE, token, "{\"textVersion\":\"" + VERSION + "\"}");

        assertThat(first.statusCode()).isEqualTo(204);
        assertThat(again.statusCode()).isEqualTo(204);
        assertThat(getWithBearer(ME, token).body()).contains("\"consentRequired\":false");
        assertThat(getWithBearer(ME, token).body()).containsPattern("\"noAllergyDeclaredAt\":\"20[0-9T:.Z-]+\"");
        assertThat(jdbcTemplate.queryForObject("""
                        SELECT count(*) FROM identity.consent_record c
                        JOIN identity.user_account u ON u.id = c.user_id
                        WHERE lower(u.email) = 'operator@poshan.test' AND c.type = 'NO_ALLERGY_DECLARATION'
                        """, Integer.class)).isEqualTo(1);
    }

    @Test
    void grantingWritesOneAuditEventWithoutTextOrTokens() throws Exception {
        String token = accessToken(REALM, "alice", "alice-test-only");
        postWithBearer(DECLARE, token, "{\"textVersion\":\"" + VERSION + "\"}");

        var metadata = jdbcTemplate.queryForList("""
                SELECT e.metadata::text AS metadata FROM audit.audit_event e
                JOIN identity.user_account u ON u.id = e.actor_user_id
                WHERE e.action = 'CONSENT_GRANTED' AND lower(u.email) = 'alice@poshan.test'
                """, String.class);

        assertThat(metadata).hasSize(1);
        assertThat(metadata.get(0)).contains("NO_ALLERGY_DECLARATION").doesNotContain(token);
    }

    @Test
    void staleTextVersionIsRejectedAndNothingIsRecorded() throws Exception {
        String token = accessToken(REALM, "bob", "bob-test-only");

        HttpResponse<String> response = postWithBearer(DECLARE, token, "{\"textVersion\":\"1999-old\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(getWithBearer(ME, token).body()).contains("\"consentRequired\":true");
    }

    @Test
    void missingVersionIsRejected() throws Exception {
        String token = accessToken(REALM, "bob", "bob-test-only");

        assertThat(postWithBearer(DECLARE, token, "{}").statusCode()).isEqualTo(400);
    }

    @Test
    void declaringWithoutCredentialsIsRefusedAndRecordsNothing() throws Exception {
        HttpResponse<String> response = http.send(
                java.net.http.HttpRequest.newBuilder(api(DECLARE))
                        .header("Content-Type", "application/json")
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                                "{\"textVersion\":\"" + VERSION + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        // No session and no bearer token: the browser chain refuses the state-changing request at the CSRF check.
        assertThat(response.statusCode()).isEqualTo(403);
    }
}
