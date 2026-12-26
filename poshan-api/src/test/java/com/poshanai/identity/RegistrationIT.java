package com.poshanai.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.market.LegalDocument;
import com.poshanai.notification.Mail;
import com.poshanai.support.CommercialIntegrationTest;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Public sign-up with a real Keycloak behind it. */
class RegistrationIT extends CommercialIntegrationTest {

    private static final String PASSWORD = "Sign-up-pass-1";

    @Test
    void aNewCustomerConfirmsTheEmailWithTheLinkFromTheMail() throws Exception {
        String email = fresh();
        assertThat(register(email, PASSWORD, true, false).statusCode()).isEqualTo(202);
        String bearer = accessToken(REALM, email, PASSWORD);
        UUID user = uuid(json(getWithBearer("/api/v1/me", bearer)), "userId");
        // Until the address is confirmed, nothing that matters is possible.
        assertThat(sendWithBearer(
                                "PUT", "/api/v1/me/addresses", bearer, jsonMapper.writeValueAsString(address("70173")))
                        .statusCode())
                .isEqualTo(403);

        String token = tokenIn(mailer.await(email, "Confirm"));
        assertThat(verify(token)).isEqualTo(204);

        assertThat(count(
                        "SELECT count(*) FROM identity.user_account WHERE id = ? AND email_verified_at IS NOT NULL",
                        user))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM identity.consent_record WHERE user_id = ? ORDER BY type", String.class, user))
                .containsExactly("ADULT_DECLARATION", "CUSTOMER_TERMS");
        assertThat(audited("EMAIL_VERIFIED", user)).isEqualTo(1);
        // Single use.
        assertThat(verify(token)).isEqualTo(400);
    }

    @Test
    void marketingConsentIsStoredOnlyWhenGiven() throws Exception {
        String email = fresh();
        register(email, PASSWORD, true, true);

        assertThat(count(
                        "SELECT count(*) FROM identity.consent_record c JOIN identity.user_account u ON u.id = c.user_id"
                                + " WHERE u.email = ? AND c.type = 'MARKETING'",
                        email))
                .isEqualTo(1);
    }

    @Test
    void aRegisteredEmailGetsTheSameAnswerAndItsOwnerIsTold() throws Exception {
        HttpResponse<String> taken = register("alice@poshan.test", PASSWORD, true, false);
        HttpResponse<String> free = register(fresh(), PASSWORD, true, false);

        assertThat(taken.statusCode()).isEqualTo(free.statusCode()).isEqualTo(202);
        assertThat(taken.body()).isEqualTo(free.body());
        mailer.await("alice@poshan.test", "already have an account");
        // The password of the existing account is untouched.
        assertThat(accessToken(REALM, "alice", "alice-test-only")).isNotBlank();
    }

    @Test
    void aShortPasswordIsRefusedTheSameWayForATakenAndAFreeEmail() throws Exception {
        assertThat(register("alice@poshan.test", "short", true, false).statusCode())
                .isEqualTo(400);
        assertThat(register(fresh(), "short", true, false).statusCode()).isEqualTo(400);
    }

    @Test
    void onlyAdultsWhoAcceptTheCurrentTermsCanSignUp() throws Exception {
        assertThat(register(fresh(), PASSWORD, false, false).statusCode()).isEqualTo(400);
        Map<String, Object> oldTerms = form(fresh(), PASSWORD, true, false);
        oldTerms.put("termsVersion", "2020-01");
        assertThat(post("/api/v1/registration", oldTerms).statusCode()).isEqualTo(400);
    }

    @Test
    void theTermsAreThoseOfTheChosenCountry() throws Exception {
        String indian = terms("IN", LegalDocument.CUSTOMER_TERMS);
        Map<String, Object> mixedUp = form(fresh(), PASSWORD, true, false);
        mixedUp.put("termsVersion", indian);
        assertThat(post("/api/v1/registration", mixedUp).statusCode()).isEqualTo(400);

        String email = fresh();
        Map<String, Object> inIndia = form(email, PASSWORD, true, false);
        inIndia.putAll(Map.of("market", "IN", "termsVersion", indian));
        assertThat(post("/api/v1/registration", inIndia).statusCode()).isEqualTo(202);
        assertThat(count(
                        "SELECT count(*) FROM identity.consent_record c JOIN identity.user_account u ON u.id = c.user_id"
                                + " WHERE u.email = ? AND c.type = 'CUSTOMER_TERMS' AND c.text_version = '" + indian
                                + "'",
                        email))
                .isEqualTo(1);
    }

    @Test
    void aLinkExpiresAfterADay() throws Exception {
        String email = fresh();
        register(email, PASSWORD, true, false);
        String token = tokenIn(mailer.await(email, "Confirm"));

        clock.set(Instant.now().plus(Duration.ofHours(25)));

        assertThat(verify(token)).isEqualTo(400);
    }

    @Test
    void atMostFiveLinksAnHour() throws Exception {
        UUID alice = userId("alice");
        for (int i = 0; i < 5; i++) {
            jdbcTemplate.update(
                    "INSERT INTO identity.email_verification (id, user_id, token_hash, expires_at, created_at)"
                            + " VALUES (gen_random_uuid(), ?, ?, now() + interval '1 day', now())",
                    alice,
                    "hash-" + i);
        }

        assertThat(status("POST", "/api/v1/me/email-verification", "alice", null))
                .isEqualTo(429);
        assertThat(status("POST", "/api/v1/me/email-verification", "bob", null)).isEqualTo(202);
    }

    private int verify(String token) throws Exception {
        return post("/api/v1/registration/verify", Map.of("token", token)).statusCode();
    }

    private HttpResponse<String> register(String email, String password, boolean adult, boolean marketing)
            throws Exception {
        return post("/api/v1/registration", form(email, password, adult, marketing));
    }

    private Map<String, Object> form(String email, String password, boolean adult, boolean marketing) {
        return new HashMap<>(Map.of(
                "firstName",
                "Nina",
                "lastName",
                "Neu",
                "email",
                email,
                "password",
                password,
                "adult",
                adult,
                "market",
                "DE",
                "termsVersion",
                terms("DE", LegalDocument.CUSTOMER_TERMS),
                "marketing",
                marketing));
    }

    private HttpResponse<String> post(String path, Object body) throws Exception {
        return http.send(
                HttpRequest.newBuilder(api(path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(body)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String fresh() {
        return "new-" + UUID.randomUUID() + "@poshan.test";
    }

    private static String tokenIn(Mail mail) {
        Matcher matcher = Pattern.compile("#(\\S+)").matcher(mail.text());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
