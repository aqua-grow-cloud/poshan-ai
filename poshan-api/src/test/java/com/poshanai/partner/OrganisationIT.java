package com.poshanai.partner;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Partner organisations as tenants: the operator sets them up, and members of one never see another. */
@TestPropertySource(properties = "poshan.commercial.enabled=true")
class OrganisationIT extends IntegrationTest {

    private static final String MINE = "/api/v1/organisations";
    private static final String OPERATOR = "/api/v1/operator/organisations";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private UUID alice;
    private UUID bob;

    @BeforeEach
    void startWithoutOrganisations() throws Exception {
        jdbcTemplate.update("DELETE FROM partner.organisation_membership");
        jdbcTemplate.update("DELETE FROM partner.organisation");
        alice = userId("alice");
        bob = userId("bob");
        userId("operator");
    }

    @Test
    void theOperatorCreatesAnOrganisationWithItsOwner() throws Exception {
        UUID kitchen = create("KITCHEN", "  Asha's Kitchen ", "ALICE@poshan.test");

        JsonNode mine = json(call("GET", MINE, "alice", null));
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("id").asText()).isEqualTo(kitchen.toString());
        assertThat(mine.get(0).get("type").asText()).isEqualTo("KITCHEN");
        assertThat(mine.get(0).get("name").asText()).isEqualTo("Asha's Kitchen");
        assertThat(mine.get(0).get("role").asText()).isEqualTo("OWNER");
        assertThat(audited("ORGANISATION_CREATED", kitchen)).isEqualTo(1);
    }

    @Test
    void aMemberOfOneOrganisationCannotTellThatAnotherExists() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");
        UUID courier = create("DELIVERY", "Courier", "bob@poshan.test");

        HttpResponse<String> own = call("GET", MINE + "/" + kitchen, "alice", null);
        HttpResponse<String> foreign = call("GET", MINE + "/" + courier, "alice", null);
        HttpResponse<String> unknown = call("GET", MINE + "/" + UUID.randomUUID(), "alice", null);

        assertThat(own.statusCode()).isEqualTo(200);
        assertThat(foreign.statusCode()).isEqualTo(404);
        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(json(foreign).get("detail")).isEqualTo(json(unknown).get("detail"));
        assertThat(call("GET", MINE, "alice", null).body()).doesNotContain(courier.toString());
    }

    @Test
    void theOperatorIsNotAMemberOfTheOrganisationsTheyCreate() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");

        assertThat(json(call("GET", MINE, "operator", null))).isEmpty();
        assertThat(call("GET", MINE + "/" + kitchen, "operator", null).statusCode())
                .isEqualTo(404);
        assertThat(call("GET", OPERATOR + "/" + kitchen, "operator", null).statusCode())
                .isEqualTo(200);
    }

    @Test
    void onePersonCanWorkForSeveralOrganisations() throws Exception {
        UUID kitchen = create("KITCHEN", "A kitchen", "alice@poshan.test");
        UUID courier = create("DELIVERY", "B courier", "bob@poshan.test");
        assertThat(add(courier, "alice@poshan.test", "STAFF").statusCode()).isEqualTo(204);

        List<String> ids = StreamSupport.stream(
                        json(call("GET", MINE, "alice", null)).spliterator(), false)
                .map(organisation -> organisation.get("id").asText())
                .toList();

        assertThat(ids).containsExactly(kitchen.toString(), courier.toString());
    }

    @Test
    void aRemovedMemberLosesAccessAtOnceAndCanBeAddedAgain() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");
        assertThat(add(kitchen, "bob@poshan.test", "STAFF").statusCode()).isEqualTo(204);
        assertThat(call("GET", MINE + "/" + kitchen, "bob", null).statusCode()).isEqualTo(200);

        assertThat(remove(kitchen, bob).statusCode()).isEqualTo(204);

        assertThat(call("GET", MINE + "/" + kitchen, "bob", null).statusCode()).isEqualTo(404);
        assertThat(json(call("GET", MINE, "bob", null))).isEmpty();
        assertThat(remove(kitchen, bob).statusCode()).isEqualTo(404);
        assertThat(add(kitchen, "bob@poshan.test", "STAFF").statusCode()).isEqualTo(204);
    }

    @Test
    void aMemberIsRemovedOnlyFromTheOrganisationNamed() throws Exception {
        create("KITCHEN", "Kitchen", "alice@poshan.test");
        UUID courier = create("DELIVERY", "Courier", "bob@poshan.test");

        assertThat(remove(courier, alice).statusCode()).isEqualTo(404);
        assertThat(json(call("GET", MINE, "alice", null))).hasSize(1);
    }

    @Test
    void theSamePersonIsNotAddedTwice() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");

        assertThat(add(kitchen, "alice@poshan.test", "STAFF").statusCode()).isEqualTo(409);
    }

    @Test
    void theLastOwnerStays() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");
        add(kitchen, "bob@poshan.test", "STAFF");

        assertThat(remove(kitchen, alice).statusCode()).isEqualTo(409);
    }

    @Test
    void twoOwnersCannotBothBeRemovedAtTheSameMoment() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");
        add(kitchen, "bob@poshan.test", "OWNER");
        String token = accessToken(REALM, "operator", "operator-test-only");

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Callable<Integer>> removals = List.of(alice, bob).stream()
                    .<Callable<Integer>>map(user ->
                            () -> sendWithBearer("DELETE", OPERATOR + "/" + kitchen + "/members/" + user, token, null)
                                    .statusCode())
                    .toList();
            List<Integer> answers = pool.invokeAll(removals).stream()
                    .map(answer -> answer.resultNow())
                    .toList();
            assertThat(answers).containsExactlyInAnyOrder(204, 409);
        }
    }

    @Test
    void onlyTheOperatorManagesOrganisations() throws Exception {
        UUID kitchen = create("KITCHEN", "Kitchen", "alice@poshan.test");
        String body = body("KITCHEN", "Mine", "alice@poshan.test");

        assertThat(call("GET", OPERATOR, "alice", null).statusCode()).isEqualTo(403);
        assertThat(call("GET", OPERATOR + "/" + kitchen, "alice", null).statusCode())
                .isEqualTo(403);
        assertThat(call("POST", OPERATOR, "alice", body).statusCode()).isEqualTo(403);
        assertThat(call("DELETE", OPERATOR + "/" + kitchen + "/members/" + alice, "alice", null)
                        .statusCode())
                .isEqualTo(403);
        // The same answer whether or not the email is registered, so an owner cannot probe for accounts.
        for (String email : List.of("bob@poshan.test", "nobody@poshan.test")) {
            assertThat(call("POST", OPERATOR + "/" + kitchen + "/members", "alice", member(email, "STAFF"))
                            .statusCode())
                    .isEqualTo(403);
        }
    }

    @Test
    void withoutALoginNothingAnswers() throws Exception {
        assertThat(get(MINE).statusCode()).isEqualTo(401);
        assertThat(get(OPERATOR).statusCode()).isEqualTo(401);
    }

    @Test
    void anOwnerNeedsAnAccount() throws Exception {
        HttpResponse<String> response =
                call("POST", OPERATOR, "operator", body("KITCHEN", "Kitchen", "nobody@poshan.test"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM partner.organisation", Integer.class))
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"type\":\"BAKERY\",\"name\":\"X\",\"ownerEmail\":\"alice@poshan.test\"}",
                "{\"type\":\"KITCHEN\",\"name\":\" \",\"ownerEmail\":\"alice@poshan.test\"}",
                "{\"name\":\"X\",\"ownerEmail\":\"alice@poshan.test\"}"
            })
    void incompleteOrganisationsAreRefused(String body) throws Exception {
        assertThat(call("POST", OPERATOR, "operator", body).statusCode()).isEqualTo(400);
    }

    private UUID create(String type, String name, String ownerEmail) throws Exception {
        HttpResponse<String> response = call("POST", OPERATOR, "operator", body(type, name, ownerEmail));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }

    private HttpResponse<String> add(UUID organisationId, String email, String role) throws Exception {
        return call("POST", OPERATOR + "/" + organisationId + "/members", "operator", member(email, role));
    }

    private HttpResponse<String> remove(UUID organisationId, UUID userId) throws Exception {
        return call("DELETE", OPERATOR + "/" + organisationId + "/members/" + userId, "operator", null);
    }

    private static String body(String type, String name, String ownerEmail) {
        return "{\"type\":\"%s\",\"name\":\"%s\",\"ownerEmail\":\"%s\"}".formatted(type, name, ownerEmail);
    }

    private static String member(String email, String role) {
        return "{\"email\":\"%s\",\"role\":\"%s\"}".formatted(email, role);
    }

    private int audited(String action, UUID targetId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM audit.audit_event WHERE action = ? AND target_id = ?",
                Integer.class,
                action,
                targetId);
    }

    private UUID userId(String user) throws Exception {
        return UUID.fromString(
                json(call("GET", "/api/v1/me", user, null)).get("userId").asText());
    }

    private HttpResponse<String> call(String method, String path, String user, String body) throws Exception {
        return sendWithBearer(method, path, accessToken(REALM, user, user + "-test-only"), body);
    }

    private JsonNode json(HttpResponse<String> response) {
        return jsonMapper.readTree(response.body());
    }
}
