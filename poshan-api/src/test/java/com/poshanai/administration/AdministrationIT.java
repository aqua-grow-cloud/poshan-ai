package com.poshanai.administration;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Staff rights are granted one by one, and the audit log is searched only by those allowed to. */
class AdministrationIT extends CommercialIntegrationTest {

    @Test
    void theOperatorGrantsAndRevokesSinglePermissions() throws Exception {
        assertThat(ok("GET", "/api/v1/me/permissions", "alice", null)).isEmpty();
        permit("alice", "AUDIT");
        assertThat(ok("GET", "/api/v1/me/permissions", "alice", null).get(0).asText())
                .isEqualTo("AUDIT");
        assertThat(status("POST", "/api/v1/operator/permissions", "alice", permission("bob")))
                .isEqualTo(403);
        ok("POST", "/api/v1/operator/permissions/revoke", "operator", permission("alice"));
        assertThat(status("GET", "/api/v1/operator/audit", "alice", null)).isEqualTo(403);
        assertThat(audited("STAFF_PERMISSION_REVOKED", userId("alice"))).isGreaterThanOrEqualTo(1);
    }

    @Test
    void onlyTheOperatorSeesWhoMayDoWhat() throws Exception {
        permit("bob", "FINANCE");
        permit("alice", "SUPPORT", "AUDIT");

        JsonNode staff = ok("GET", "/api/v1/operator/permissions", "operator", null);

        assertThat(staff).hasSize(2);
        assertThat(staff.get(0).get("email").asText()).isEqualTo(email("alice"));
        assertThat(uuid(staff.get(0), "userId")).isEqualTo(userId("alice"));
        assertThat(staff.get(0).get("name").asText()).isNotBlank();
        assertThat(staff.get(0).get("permissions").toString()).isEqualTo("[\"SUPPORT\",\"AUDIT\"]");
        assertThat(staff.get(1).get("permissions").toString()).isEqualTo("[\"FINANCE\"]");
        assertThat(status("GET", "/api/v1/operator/permissions", "alice", null)).isEqualTo(403);
    }

    @Test
    void anUnconfirmedEmailGetsNoRights() throws Exception {
        jdbcTemplate.update(
                "UPDATE identity.user_account SET email_verified_at = NULL WHERE email = 'bob@poshan.test'");

        assertThat(status("POST", "/api/v1/operator/permissions", "operator", permission("bob")))
                .isEqualTo(400);
    }

    @Test
    void searchingForAPersonNeedsAReasonAndIsItselfLogged() throws Exception {
        permit("alice", "AUDIT");
        UUID area = area("Stuttgart", "70173");
        String about = "/api/v1/operator/audit?actorUserId=" + userId("operator");

        assertThat(status("GET", about, "alice", null)).isEqualTo(400);
        assertThat(ok("GET", about + "&purpose=complaint", "alice", null)).isNotEmpty();
        JsonNode history = ok("GET", "/api/v1/operator/audit?targetId=" + area, "alice", null);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).get("action").asText()).isEqualTo("AREA_CREATED");
        assertThat(history.get(0).get("actor").asText()).isEqualTo(displayName("operator"));
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'AUDIT_SEARCHED' AND actor_user_id = ?"
                                + " AND metadata->>'purpose' = 'complaint'",
                        userId("alice")))
                .isGreaterThanOrEqualTo(1);
        assertThat(status("GET", "/api/v1/operator/audit", "operator", null)).isEqualTo(403);
    }

    private static Map<String, Object> permission(String user) {
        return Map.of("email", email(user), "permission", "AUDIT");
    }

    private String displayName(String user) throws Exception {
        return jdbcTemplate.queryForObject(
                "SELECT display_name FROM identity.user_account WHERE id = ?", String.class, userId(user));
    }
}
