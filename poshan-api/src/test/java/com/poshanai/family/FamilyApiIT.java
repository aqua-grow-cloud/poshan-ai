package com.poshanai.family;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class FamilyApiIT extends FamilyIntegrationTest {

    @Test
    void operatorCreatesAFamilyAndSeesItInTheList() throws Exception {
        UUID id = createFamily("Sharma");

        JsonNode list = json(get(OPERATOR_FAMILIES, "operator"));
        JsonNode row = list.get(0);
        assertThat(row.get("id").asText()).isEqualTo(id.toString());
        assertThat(row.get("name").asText()).isEqualTo("Sharma");
        assertThat(row.get("memberCount").asLong()).isZero();
        assertThat(row.get("pendingInvitationCount").asLong()).isZero();
    }

    @Test
    void aFamilyNeedsAName() throws Exception {
        assertThat(call("POST", OPERATOR_FAMILIES, "operator", "{\"name\":\"  \"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(call("POST", OPERATOR_FAMILIES, "operator", "{}").statusCode())
                .isEqualTo(400);
    }

    @Test
    void anAdminLinkIsShownOnceAndOnlyItsHashIsStored() throws Exception {
        UUID familyId = createFamily("Sharma");

        HttpResponse<String> response =
                call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{\"label\":\"Priya\"}");

        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode link = json(response);
        String url = link.get("joinUrl").asText();
        assertThat(url).contains("/join/");
        String token = url.substring(url.lastIndexOf('/') + 1);
        assertThat(token).hasSize(43);
        assertThat(link.get("invitation").get("role").asText()).isEqualTo("FAMILY_ADMIN");
        assertThat(link.get("invitation").get("state").asText()).isEqualTo("PENDING");
        String stored = jdbcTemplate.queryForObject(
                "SELECT token_hash FROM family.family_invitation WHERE family_group_id = ?", String.class, familyId);
        assertThat(stored).hasSize(64).isNotEqualTo(token);
        // The secret appears nowhere in the detail the operator reads later.
        assertThat(get(OPERATOR_FAMILIES + "/" + familyId, "operator").body()).doesNotContain(token);
        assertThat(json(get(OPERATOR_FAMILIES, "operator"))
                        .get(0)
                        .get("pendingInvitationCount")
                        .asLong())
                .isEqualTo(1);
    }

    @Test
    void renewingGivesANewSecretAndKillsTheOldOne() throws Exception {
        UUID familyId = createFamily("Sharma");
        JsonNode first = json(call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{}"));
        UUID invitationId = UUID.fromString(first.get("invitation").get("id").asText());
        String oldHash = storedHash(invitationId);

        HttpResponse<String> renewed = call(
                "POST",
                OPERATOR_FAMILIES + "/" + familyId + "/invitations/" + invitationId + "/renew",
                "operator",
                null);

        assertThat(renewed.statusCode()).isEqualTo(200);
        assertThat(json(renewed).get("joinUrl").asText())
                .isNotEqualTo(first.get("joinUrl").asText());
        assertThat(storedHash(invitationId)).isNotEqualTo(oldHash);
        assertThat(count("SELECT count(*) FROM family.family_invitation WHERE token_hash = ?", oldHash))
                .isZero();
    }

    @Test
    void aRevokedLinkStaysRevokedAndCannotBeRenewed() throws Exception {
        UUID familyId = createFamily("Sharma");
        UUID invitationId = UUID.fromString(
                json(call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{}"))
                        .get("invitation")
                        .get("id")
                        .asText());
        String path = OPERATOR_FAMILIES + "/" + familyId + "/invitations/" + invitationId;

        assertThat(call("DELETE", path, "operator", null).statusCode()).isEqualTo(204);
        assertThat(call("DELETE", path, "operator", null).statusCode()).isEqualTo(204);

        assertThat(get(OPERATOR_FAMILIES + "/" + familyId, "operator").body()).contains("REVOKED");
        HttpResponse<String> renew = call("POST", path + "/renew", "operator", null);
        assertThat(renew.statusCode()).isEqualTo(409);
        assertThat(renew.body()).contains("revoked");
    }

    @Test
    void anExpiredLinkIsShownAsExpiredAndRenewingReopensIt() throws Exception {
        UUID familyId = createFamily("Sharma");
        UUID invitationId = UUID.fromString(
                json(call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{}"))
                        .get("invitation")
                        .get("id")
                        .asText());
        jdbcTemplate.update(
                "UPDATE family.family_invitation SET expires_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                invitationId);

        assertThat(get(OPERATOR_FAMILIES + "/" + familyId, "operator").body()).contains("EXPIRED");
        assertThat(json(get(OPERATOR_FAMILIES, "operator"))
                        .get(0)
                        .get("pendingInvitationCount")
                        .asLong())
                .isZero();

        call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations/" + invitationId + "/renew", "operator", null);
        assertThat(get(OPERATOR_FAMILIES + "/" + familyId, "operator").body()).contains("PENDING");
    }

    @Test
    void unknownIdsAreNotFound() throws Exception {
        UUID unknown = UUID.randomUUID();
        UUID familyId = createFamily("Sharma");

        assertThat(get(OPERATOR_FAMILIES + "/" + unknown, "operator").statusCode())
                .isEqualTo(404);
        assertThat(call("POST", OPERATOR_FAMILIES + "/" + unknown + "/invitations", "operator", "{}")
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + familyId + "/invitations/" + unknown, "operator", null)
                        .statusCode())
                .isEqualTo(404);
    }

    @Test
    void aFamilyAlwaysKeepsAnAdmin() throws Exception {
        UUID familyId = createFamily("Sharma");
        UUID aliceId = putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);
        UUID carolId = putInFamily(familyId, "carol", FamilyRole.FAMILY_ADMIN);

        // Two admins: one may be removed. The last one may not.
        assertThat(call("DELETE", FAMILY + "/members/" + carolId, "alice", null).statusCode())
                .isEqualTo(204);
        HttpResponse<String> last = call("DELETE", FAMILY + "/members/" + aliceId, "alice", null);

        assertThat(last.statusCode()).isEqualTo(409);
        assertThat(last.body()).contains("at least one admin");
        assertThat(get(FAMILY, "carol").statusCode()).isEqualTo(404);
    }

    @Test
    void theOperatorRemovesAMemberOfAnyFamilyAndItIsAudited() throws Exception {
        UUID familyId = createFamily("Sharma");
        putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);
        UUID bobId = putInFamily(familyId, "bob", FamilyRole.FAMILY_MEMBER);

        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + familyId + "/members/" + bobId, "operator", null)
                        .statusCode())
                .isEqualTo(204);

        assertThat(get(FAMILY, "bob").statusCode()).isEqualTo(404);
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event e JOIN identity.user_account u ON u.id = e.actor_user_id"
                                + " WHERE e.action = 'MEMBER_REMOVED' AND e.family_group_id = ? AND lower(u.email) = 'operator@poshan.test'",
                        familyId))
                .isEqualTo(1);
    }

    @Test
    void theOperatorCannotRemoveTheLastAdminButCanOnceAnotherExists() throws Exception {
        UUID familyId = createFamily("Sharma");
        UUID aliceId = putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);

        HttpResponse<String> refused =
                call("DELETE", OPERATOR_FAMILIES + "/" + familyId + "/members/" + aliceId, "operator", null);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("at least one admin");

        putInFamily(familyId, "carol", FamilyRole.FAMILY_ADMIN);
        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + familyId + "/members/" + aliceId, "operator", null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(get(FAMILY, "alice").statusCode()).isEqualTo(404);
        assertThat(get(FAMILY, "carol").statusCode()).isEqualTo(200);
    }

    @Test
    void anAdminCannotRemoveThemselves() throws Exception {
        UUID familyId = createFamily("Sharma");
        UUID aliceId = putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);
        putInFamily(familyId, "carol", FamilyRole.FAMILY_ADMIN);

        HttpResponse<String> response = call("DELETE", FAMILY + "/members/" + aliceId, "alice", null);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(get(FAMILY, "alice").statusCode()).isEqualTo(200);
    }

    @Test
    void anAdminPromotesAndDemotesAndEveryChangeIsAudited() throws Exception {
        UUID familyId = createFamily("Sharma");
        putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);
        UUID bobId = putInFamily(familyId, "bob", FamilyRole.FAMILY_MEMBER);

        assertThat(call("PUT", FAMILY + "/members/" + bobId + "/role", "alice", "{\"role\":\"FAMILY_ADMIN\"}")
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(get(FAMILY, "bob")).get("role").asText()).isEqualTo("FAMILY_ADMIN");
        assertThat(call("PUT", FAMILY + "/members/" + bobId + "/role", "alice", "{\"role\":\"FAMILY_MEMBER\"}")
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(get(FAMILY, "bob")).get("role").asText()).isEqualTo("FAMILY_MEMBER");
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'MEMBER_ROLE_CHANGED' AND family_group_id = ?",
                        familyId))
                .isEqualTo(2);
    }

    @Test
    void theLastAdminCannotBeDemotedAndAnUnknownRoleIsRefused() throws Exception {
        UUID familyId = createFamily("Sharma");
        UUID aliceId = putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);

        HttpResponse<String> demote =
                call("PUT", FAMILY + "/members/" + aliceId + "/role", "alice", "{\"role\":\"FAMILY_MEMBER\"}");

        assertThat(demote.statusCode()).isEqualTo(409);
        assertThat(demote.body()).contains("at least one admin");
        assertThat(call("PUT", FAMILY + "/members/" + aliceId + "/role", "alice", "{\"role\":\"OWNER\"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(call("PUT", FAMILY + "/members/" + aliceId + "/role", "alice", "{}")
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void anAdminRenamesTheFamilyAndItIsAudited() throws Exception {
        UUID familyId = createFamily("Sharma");
        putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);

        HttpResponse<String> response = call("PATCH", FAMILY, "alice", "{\"name\":\"  Sharma-Rao  \"}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(json(response).get("name").asText()).isEqualTo("Sharma-Rao");
        assertThat(json(get(FAMILY, "alice")).get("name").asText()).isEqualTo("Sharma-Rao");
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'FAMILY_RENAMED' AND family_group_id = ?",
                        familyId))
                .isEqualTo(1);
        assertThat(call("PATCH", FAMILY, "alice", "{\"name\":\"   \"}").statusCode())
                .isEqualTo(400);
    }

    @Test
    void aRemovedMemberLosesAccessAndTheRemovalIsAudited() throws Exception {
        UUID familyId = createFamily("Sharma");
        putInFamily(familyId, "alice", FamilyRole.FAMILY_ADMIN);
        UUID bobId = putInFamily(familyId, "bob", FamilyRole.FAMILY_MEMBER);

        assertThat(call("DELETE", FAMILY + "/members/" + bobId, "alice", null).statusCode())
                .isEqualTo(204);

        assertThat(get(FAMILY, "bob").statusCode()).isEqualTo(404);
        assertThat(count(
                        "SELECT count(*) FROM family.family_membership WHERE user_id = ? AND status = 'REMOVED'",
                        bobId))
                .isEqualTo(1);
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'MEMBER_REMOVED' AND family_group_id = ?",
                        familyId))
                .isEqualTo(1);
    }

    @Test
    void aPersonCanBeInOnlyOneFamilyAtATime() throws Exception {
        UUID first = createFamily("First");
        UUID second = createFamily("Second");
        putInFamily(first, "alice", FamilyRole.FAMILY_ADMIN);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> putInFamily(second, "alice", FamilyRole.FAMILY_MEMBER))
                .hasMessageContaining("family_membership_one_active_family");
    }

    @Test
    void everyActionIsAuditedWithoutSecrets() throws Exception {
        UUID familyId = createFamily("Sharma");
        JsonNode link = json(
                call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations", "operator", "{\"label\":\"Priya\"}"));
        UUID invitationId = UUID.fromString(link.get("invitation").get("id").asText());
        String token = link.get("joinUrl")
                .asText()
                .substring(link.get("joinUrl").asText().lastIndexOf('/') + 1);
        call("POST", OPERATOR_FAMILIES + "/" + familyId + "/invitations/" + invitationId + "/renew", "operator", null);
        call("DELETE", OPERATOR_FAMILIES + "/" + familyId + "/invitations/" + invitationId, "operator", null);

        List<String> actions = jdbcTemplate.queryForList(
                "SELECT action FROM audit.audit_event WHERE family_group_id = ? ORDER BY occurred_at",
                String.class,
                familyId);
        assertThat(actions)
                .containsExactly("FAMILY_CREATED", "INVITATION_CREATED", "INVITATION_RENEWED", "INVITATION_REVOKED");
        List<String> metadata = jdbcTemplate.queryForList(
                "SELECT metadata::text FROM audit.audit_event WHERE family_group_id = ?", String.class, familyId);
        assertThat(String.join(" ", metadata)).doesNotContain(token).doesNotContain("Priya");
    }

    private String storedHash(UUID invitationId) {
        return jdbcTemplate.queryForObject(
                "SELECT token_hash FROM family.family_invitation WHERE id = ?", String.class, invitationId);
    }
}
