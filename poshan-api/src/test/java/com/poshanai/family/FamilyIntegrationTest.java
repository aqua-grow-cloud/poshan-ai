package com.poshanai.family;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared helpers for the family tests. Families are created through the real operator API; members are put
 * into families directly in the database, because the public join step is a separate pull request.
 */
public abstract class FamilyIntegrationTest extends IntegrationTest {

    protected static final String FAMILY = "/api/v1/family";
    protected static final String OPERATOR_FAMILIES = "/api/v1/operator/families";

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected JsonMapper jsonMapper;

    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    @BeforeEach
    void wipeFamilyData() {
        // Plans carry the family of their owner, so they go before the families.
        jdbcTemplate.update("DELETE FROM mealplanning.generation_run");
        jdbcTemplate.update("DELETE FROM mealplanning.meal_plan_entry");
        jdbcTemplate.update("DELETE FROM mealplanning.meal_plan");
        jdbcTemplate.update("DELETE FROM family.family_invitation");
        jdbcTemplate.update("DELETE FROM family.family_membership");
        jdbcTemplate.update("DELETE FROM family.family_group");
    }

    /** Calls the API as one of the test users (alice, bob, carol, dave, operator). */
    protected HttpResponse<String> call(String method, String path, String user, String jsonBody) throws Exception {
        String token = tokens.computeIfAbsent(user, name -> {
            try {
                return accessToken(REALM, name, name + "-test-only");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        return sendWithBearer(method, path, token, jsonBody);
    }

    protected HttpResponse<String> get(String path, String user) throws Exception {
        return call("GET", path, user, null);
    }

    protected JsonNode json(HttpResponse<String> response) {
        return jsonMapper.readTree(response.body());
    }

    protected UUID createFamily(String name) throws Exception {
        HttpResponse<String> response = call("POST", OPERATOR_FAMILIES, "operator", "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }

    /** Makes the user an active member of the family, creating their account first. Returns the user's id. */
    protected UUID putInFamily(UUID familyId, String user, FamilyRole role) throws Exception {
        UUID userId =
                UUID.fromString(json(get("/api/v1/me", user)).get("userId").asText());
        jdbcTemplate.update(
                "INSERT INTO family.family_membership (id, family_group_id, user_id, role, status, joined_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, 'ACTIVE', ?, ?)",
                UUID.randomUUID(),
                familyId,
                userId,
                role.name(),
                java.sql.Timestamp.from(Instant.now()),
                java.sql.Timestamp.from(Instant.now()));
        return userId;
    }

    protected UUID createMemberLink(String admin) throws Exception {
        HttpResponse<String> response = call("POST", FAMILY + "/invitations", admin, "{\"label\":\"Guest\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json(response).get("invitation").get("id").asText());
    }

    protected int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }
}
