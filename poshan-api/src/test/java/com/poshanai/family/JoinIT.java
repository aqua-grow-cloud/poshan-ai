package com.poshanai.family;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.identity.ConsentTexts;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

/** Joining a family with a join link: the public pages, with a real Keycloak behind them. */
@ExtendWith(OutputCaptureExtension.class)
class JoinIT extends FamilyIntegrationTest {

    private static final String PASSWORD = "Join-test-pass-1";
    private static final String VERSION = ConsentTexts.NO_ALLERGY_DECLARATION_VERSION;

    private UUID familyId;

    @BeforeEach
    void aFamily() throws Exception {
        familyId = createFamily("Sharma");
    }

    @Test
    void anAdminLinkLetsTheFirstAdminJoinWithAWorkingLoginAndFullAccount() throws Exception {
        String token = adminLink();

        HttpResponse<String> joined = join(token, "Priya", "Sharma", "priya@poshan.test", PASSWORD, VERSION);

        assertThat(joined.statusCode()).as(joined.body()).isEqualTo(201);
        // The new person can sign in with what they typed, and is already a complete, consented family admin.
        String bearer = accessToken(REALM, "priya@poshan.test", PASSWORD);
        JsonNode me = json(getWithBearer("/api/v1/me", bearer));
        assertThat(me.get("displayName").asText()).isEqualTo("Priya Sharma");
        assertThat(me.get("consentRequired").asBoolean()).isFalse();
        JsonNode family = json(getWithBearer(FAMILY, bearer));
        assertThat(family.get("name").asText()).isEqualTo("Sharma");
        assertThat(family.get("role").asText()).isEqualTo("FAMILY_ADMIN");
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'INVITATION_ACCEPTED' AND family_group_id = ?",
                        familyId))
                .isEqualTo(1);
        assertThat(get(OPERATOR_FAMILIES + "/" + familyId, "operator").body()).contains("ACCEPTED", "Priya Sharma");
    }

    @Test
    void anAdminThenInvitesAMemberWhoJoinsThroughTheirOwnLink() throws Exception {
        join(adminLink(), "Priya", "Sharma", "priya2@poshan.test", PASSWORD, VERSION);
        String admin = accessToken(REALM, "priya2@poshan.test", PASSWORD);
        JsonNode link = json(sendWithBearer("POST", FAMILY + "/invitations", admin, "{\"label\":\"Arun\"}"));
        String memberToken = tokenOf(link);

        assertThat(join(memberToken, "Arun", "Sharma", "arun@poshan.test", PASSWORD, VERSION)
                        .statusCode())
                .isEqualTo(201);

        JsonNode memberFamily = json(getWithBearer(FAMILY, accessToken(REALM, "arun@poshan.test", PASSWORD)));
        assertThat(memberFamily.get("name").asText()).isEqualTo("Sharma");
        assertThat(memberFamily.get("role").asText()).isEqualTo("FAMILY_MEMBER");
        assertThat(sendWithBearer("GET", FAMILY + "/members", admin, null).body())
                .contains("Priya Sharma", "Arun Sharma");
    }

    @Test
    void thePreviewNamesTheFamilyOnlyForAValidLink() throws Exception {
        String token = adminLink();

        JsonNode valid = json(preview(token));
        assertThat(valid.get("status").asText()).isEqualTo("VALID");
        assertThat(valid.get("familyName").asText()).isEqualTo("Sharma");
        assertThat(valid.get("role").asText()).isEqualTo("FAMILY_ADMIN");
        assertThat(valid.get("declarationVersion").asText()).isEqualTo(VERSION);

        JsonNode unknown = json(preview("not-a-link-" + UUID.randomUUID()));
        assertThat(unknown.get("status").asText()).isEqualTo("UNKNOWN");
        assertThat(unknown.get("familyName").isNull()).isTrue();
        assertThat(unknown.get("declarationVersion").isNull()).isTrue();
    }

    @Test
    void aUsedExpiredOrRevokedLinkSaysSoAndCreatesNothing() throws Exception {
        String used = adminLink();
        join(used, "Priya", "Sharma", "used1@poshan.test", PASSWORD, VERSION);
        String expired = adminLink();
        jdbcTemplate.update(
                "UPDATE family.family_invitation SET expires_at = ? WHERE token_hash = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                hashOf(expired));
        JsonNode revokedLink =
                json(call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{}"));
        String revoked = tokenOf(revokedLink);
        call(
                "DELETE",
                OPERATOR_FAMILIES + "/" + familyId + "/invitations/"
                        + revokedLink.get("invitation").get("id").asText(),
                "operator",
                null);

        assertThat(json(preview(used)).get("status").asText()).isEqualTo("USED");
        assertThat(json(preview(expired)).get("status").asText()).isEqualTo("EXPIRED");
        assertThat(json(preview(revoked)).get("status").asText()).isEqualTo("REVOKED");
        assertThat(json(preview(used)).get("familyName").isNull()).isTrue();

        HttpResponse<String> usedAgain = join(used, "Second", "Person", "used2@poshan.test", PASSWORD, VERSION);
        HttpResponse<String> expiredTry = join(expired, "Late", "Person", "late@poshan.test", PASSWORD, VERSION);
        HttpResponse<String> revokedTry =
                join(revoked, "Cancelled", "Person", "cancelled@poshan.test", PASSWORD, VERSION);
        assertThat(usedAgain.statusCode()).isEqualTo(409);
        assertThat(usedAgain.body()).contains("already been used");
        assertThat(expiredTry.statusCode()).isEqualTo(409);
        assertThat(expiredTry.body()).contains("expired");
        assertThat(revokedTry.statusCode()).isEqualTo(409);
        assertThat(revokedTry.body()).contains("cancelled");
        // No login was made for any of the refused attempts.
        assertThat(canSignIn("used2@poshan.test")).isFalse();
        assertThat(canSignIn("late@poshan.test")).isFalse();
        assertThat(canSignIn("cancelled@poshan.test")).isFalse();
    }

    @Test
    void aLinkThatNeverExistedIsNotFound() throws Exception {
        HttpResponse<String> response =
                join("made-up-" + UUID.randomUUID(), "Eve", "Example", "eve@poshan.test", PASSWORD, VERSION);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(canSignIn("eve@poshan.test")).isFalse();
    }

    @Test
    void aTakenEmailIsRefusedAndTheLinkStaysUsable() throws Exception {
        join(adminLink(), "Priya", "Sharma", "taken@poshan.test", PASSWORD, VERSION);
        String second = memberLinkOf("taken@poshan.test");

        HttpResponse<String> response = join(second, "Other", "Person", "TAKEN@poshan.test", PASSWORD, VERSION);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("already exists");
        assertThat(json(preview(second)).get("status").asText()).isEqualTo("VALID");
    }

    @Test
    void aWeakPasswordIsRefusedWithTheRuleAndNothingIsLeftBehind() throws Exception {
        String token = adminLink();

        HttpResponse<String> response = join(token, "Priya", "Sharma", "weak@poshan.test", "short", VERSION);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("minimum length 8");
        assertThat(canSignIn("weak@poshan.test")).isFalse();
        assertThat(json(preview(token)).get("status").asText()).isEqualTo("VALID");
        assertThat(count("SELECT count(*) FROM identity.user_account WHERE lower(email) = 'weak@poshan.test'"))
                .isZero();
    }

    @Test
    void aStaleDeclarationTextOrABadFormIsRefusedBeforeAnythingIsCreated() throws Exception {
        String token = adminLink();

        assertThat(join(token, "Priya", "Sharma", "stale@poshan.test", PASSWORD, "1999-old")
                        .statusCode())
                .isEqualTo(400);
        assertThat(join(token, "Priya", "Sharma", "not-an-email", PASSWORD, VERSION)
                        .statusCode())
                .isEqualTo(400);
        assertThat(join(token, "", "Sharma", "blank@poshan.test", PASSWORD, VERSION)
                        .statusCode())
                .isEqualTo(400);
        assertThat(canSignIn("stale@poshan.test")).isFalse();
        assertThat(canSignIn("blank@poshan.test")).isFalse();
        assertThat(json(preview(token)).get("status").asText()).isEqualTo("VALID");
    }

    @Test
    void twoPeopleUsingOneLinkAtOnceLeaveExactlyOneMemberAndNoStrayLogin() throws Exception {
        String token = adminLink();
        Callable<Integer> first = () -> join(token, "One", "Person", "race1@poshan.test", PASSWORD, VERSION)
                .statusCode();
        Callable<Integer> second = () -> join(token, "Two", "Person", "race2@poshan.test", PASSWORD, VERSION)
                .statusCode();

        List<Integer> statuses;
        try (var pool = Executors.newFixedThreadPool(2)) {
            statuses = pool.invokeAll(List.of(first, second)).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .toList();
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(canSignIn("race1@poshan.test") ^ canSignIn("race2@poshan.test"))
                .isTrue();
        assertThat(count("SELECT count(*) FROM family.family_membership WHERE family_group_id = ?", familyId))
                .isEqualTo(1);
    }

    @Test
    void ifTheDatabaseStepFailsTheNewLoginIsRemovedAgain() throws Exception {
        // An account with this email exists in our database but not in the sign-in system, so creating the
        // login succeeds and the database step then refuses it: the login must not be left behind.
        jdbcTemplate.update(
                "INSERT INTO identity.user_account (id, login_id, email, display_name, status, is_platform_operator, created_at, updated_at, version)"
                        + " VALUES (?, ?, 'ghost@poshan.test', 'Ghost', 'ACTIVE', false, now(), now(), 0)",
                UUID.randomUUID(),
                "login-ghost-" + UUID.randomUUID());
        String token = adminLink();

        HttpResponse<String> response = join(token, "New", "Person", "ghost@poshan.test", PASSWORD, VERSION);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(canSignIn("ghost@poshan.test")).isFalse();
        assertThat(json(preview(token)).get("status").asText()).isEqualTo("VALID");
        assertThat(count("SELECT count(*) FROM family.family_membership WHERE family_group_id = ?", familyId))
                .isZero();
    }

    @Test
    void neitherPasswordNorLinkSecretReachesLogsAuditOrTheDatabase(CapturedOutput output) throws Exception {
        String token = adminLink();
        join(token, "Eve", "Example", "weakeve@poshan.test", "short", VERSION);
        join(token, "Priya", "Sharma", "secrets@poshan.test", PASSWORD, VERSION);

        assertThat(output.getAll())
                .doesNotContain(PASSWORD)
                .doesNotContain("short")
                .doesNotContain(token);
        List<String> audit = jdbcTemplate.queryForList(
                "SELECT metadata::text FROM audit.audit_event WHERE family_group_id = ?", String.class, familyId);
        assertThat(String.join(" ", audit)).doesNotContain(PASSWORD).doesNotContain(token);
        assertThat(count("SELECT count(*) FROM family.family_invitation WHERE token_hash = ?", token))
                .isZero();
    }

    private String adminLink() throws Exception {
        HttpResponse<String> response =
                call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{\"label\":\"Admin\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return tokenOf(json(response));
    }

    /** A member link made by an admin who has already joined (their email is the sign-in). */
    private String memberLinkOf(String adminEmail) throws Exception {
        String admin = accessToken(REALM, adminEmail, PASSWORD);
        return tokenOf(json(sendWithBearer("POST", FAMILY + "/invitations", admin, "{}")));
    }

    private static String tokenOf(JsonNode link) {
        String url = link.get("joinUrl").asText();
        return url.substring(url.lastIndexOf('/') + 1);
    }

    private String hashOf(String token) {
        return new com.poshanai.family.internal.InvitationTokens().hash(token);
    }

    private HttpResponse<String> preview(String token) throws Exception {
        return postPublic("/api/v1/join/preview", "{\"token\":\"" + token + "\"}");
    }

    private HttpResponse<String> join(
            String token, String first, String last, String email, String password, String version) throws Exception {
        String body =
                "{\"token\":\"%s\",\"firstName\":\"%s\",\"lastName\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"declarationVersion\":\"%s\"}"
                        .formatted(token, first, last, email, password, version);
        return postPublic("/api/v1/join", body);
    }

    /** No credentials at all, like a visitor who just opened the link. */
    private HttpResponse<String> postPublic(String path, String json) throws Exception {
        return http.send(
                HttpRequest.newBuilder(api(path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private boolean canSignIn(String email) {
        try {
            accessToken(REALM, email, PASSWORD);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
