package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.catalogue.CatalogueIntegrationTest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import tools.jackson.databind.JsonNode;

/** Shared helpers for plan tests: two families, people in them, and calls to the plan API. */
public abstract class PlanningIntegrationTest extends CatalogueIntegrationTest {

    protected static final String PLAN = "/api/v1/me/meal-plan";

    protected final LocalDate today = LocalDate.now(ZoneId.of("Europe/Berlin"));
    protected final LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

    protected UUID familyA;
    protected UUID familyB;

    @BeforeEach
    void resetFamilies() throws Exception {
        // The superclass has already cleared plans, preferences and the catalogue.
        jdbcTemplate.update("DELETE FROM family.family_invitation");
        jdbcTemplate.update("DELETE FROM family.family_membership");
        jdbcTemplate.update("DELETE FROM family.family_group");
        familyA = createFamily("Family A");
        familyB = createFamily("Family B");
        putInFamily(familyA, "alice");
        putInFamily(familyA, "carol");
        putInFamily(familyB, "bob");
    }

    protected UUID createFamily(String name) throws Exception {
        HttpResponse<String> response =
                call("POST", "/api/v1/operator/families", "operator", "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json(response).get("id").asText());
    }

    protected void putInFamily(UUID familyId, String user) throws Exception {
        UUID userId =
                UUID.fromString(json(get("/api/v1/me", user)).get("userId").asText());
        jdbcTemplate.update(
                "INSERT INTO family.family_membership (id, family_group_id, user_id, role, status, joined_at, updated_at)"
                        + " VALUES (?, ?, ?, 'FAMILY_MEMBER', 'ACTIVE', ?, ?)",
                UUID.randomUUID(),
                familyId,
                userId,
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()));
    }

    protected HttpResponse<String> set(String user, LocalDate date, String slot, UUID recipe) throws Exception {
        return call(
                "PUT",
                PLAN + "/entries",
                user,
                "{\"date\":\"" + date + "\",\"slot\":\"" + slot + "\",\"recipeId\":\"" + recipe + "\"}");
    }

    protected JsonNode week(String user, LocalDate anyDay) throws Exception {
        HttpResponse<String> response = get(PLAN + "?week=" + anyDay, user);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response);
    }

    protected JsonNode day(JsonNode week, LocalDate date) {
        for (JsonNode day : week.get("days")) {
            if (day.get("date").asText().equals(date.toString())) {
                return day;
            }
        }
        throw new AssertionError("No such day " + date);
    }

    protected void saveProfile(String user, String json) throws Exception {
        assertThat(call("PUT", "/api/v1/me/profile", user, json).statusCode()).isEqualTo(200);
    }
}
