package com.poshanai.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

class MeControllerIT extends IntegrationTest {

    private static final String ME = "/api/v1/me";

    @Test
    void validTokenReturnsTheCallersIdentity() throws Exception {
        HttpResponse<String> response = getWithBearer(ME, accessToken(REALM, "alice", "alice-test-only"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("\"email\":\"alice@poshan.test\"")
                .contains("\"displayName\":\"Alice Example\"")
                .contains("\"roles\":[]")
                .containsPattern("\"loginId\":\"[0-9a-f-]{36}\"");
    }

    @Test
    void realmRolesAreExposedForTheOperator() throws Exception {
        HttpResponse<String> response = getWithBearer(ME, accessToken(REALM, "operator", "operator-test-only"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"roles\":[\"PLATFORM_OPERATOR\"]");
    }

    @Test
    void noCredentialsIsRejectedWithProblemJsonAndNoRedirect() throws Exception {
        HttpResponse<String> response = get(ME);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("application/problem+json"));
        assertThat(response.headers().firstValue("Location")).isEmpty();
        assertThat(response.body()).contains("\"status\":401");
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = accessToken(REALM, "alice", "alice-test-only");
        int signatureStart = token.lastIndexOf('.') + 1;
        char first = token.charAt(signatureStart);
        String tampered =
                token.substring(0, signatureStart) + (first == 'A' ? 'B' : 'A') + token.substring(signatureStart + 1);

        assertThat(getWithBearer(ME, tampered).statusCode()).isEqualTo(401);
    }

    @Test
    void tokenFromAnotherRealmIsRejected() throws Exception {
        String foreign = accessToken(OTHER_REALM, "alice", "alice-test-only");

        assertThat(getWithBearer(ME, foreign).statusCode()).isEqualTo(401);
    }

    @Test
    void malformedBearerTokenIsRejected() throws Exception {
        assertThat(getWithBearer(ME, "not-a-jwt").statusCode()).isEqualTo(401);
    }

    @Test
    void browserLoginStartsAuthorizationCodeFlowWithPkce() throws Exception {
        HttpResponse<String> response = get("/oauth2/authorization/keycloak");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location"))
                .hasValueSatisfying(location -> assertThat(location)
                        .startsWith(keycloakUrl() + "/realms/" + REALM + "/protocol/openid-connect/auth")
                        .contains("response_type=code")
                        .contains("code_challenge_method=S256")
                        .contains("code_challenge="));
    }

    @Test
    void logoutWithoutCsrfTokenIsForbidden() throws Exception {
        HttpResponse<String> response = http.send(
                HttpRequest.newBuilder(api("/logout"))
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void theCallerIsNotPartOfTheApiContract() throws Exception {
        HttpResponse<String> response =
                getWithBearer("/api/v1/openapi", accessToken(REALM, "alice", "alice-test-only"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("/api/v1/me")
                .doesNotContain("AccountView")
                .doesNotContain("CurrentUser")
                .doesNotContain("\"authentication\"");
    }
}
