package com.poshanai.family;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Cross-family isolation. Family A: alice (admin), bob (member). Family B: carol (admin), dave (member).
 * Every tenant endpoint is tried with the other family's ids.
 */
class FamilyIsolationIT extends FamilyIntegrationTest {

    private UUID familyA;
    private UUID familyB;
    private UUID bobId;

    @BeforeEach
    void twoFamilies() throws Exception {
        familyA = createFamily("Family A");
        familyB = createFamily("Family B");
        putInFamily(familyA, "alice", FamilyRole.FAMILY_ADMIN);
        bobId = putInFamily(familyA, "bob", FamilyRole.FAMILY_MEMBER);
        putInFamily(familyB, "carol", FamilyRole.FAMILY_ADMIN);
        putInFamily(familyB, "dave", FamilyRole.FAMILY_MEMBER);
    }

    @Test
    void everyoneSeesOnlyTheirOwnFamily() throws Exception {
        assertThat(json(get(FAMILY, "alice")).get("name").asText()).isEqualTo("Family A");
        assertThat(json(get(FAMILY, "bob")).get("name").asText()).isEqualTo("Family A");
        assertThat(json(get(FAMILY, "carol")).get("name").asText()).isEqualTo("Family B");
        assertThat(json(get(FAMILY, "dave")).get("role").asText()).isEqualTo("FAMILY_MEMBER");
    }

    @Test
    void theMembersListNeverContainsAnotherFamily() throws Exception {
        String members = get(FAMILY + "/members", "alice").body();

        assertThat(members).contains("Alice Example", "Bob Example").doesNotContain("Carol", "Dave");
    }

    @Test
    void anotherFamilysAdminCannotTouchALinkOfThisFamily() throws Exception {
        UUID link = createMemberLink("alice");

        assertThat(call("DELETE", FAMILY + "/invitations/" + link, "carol", null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("POST", FAMILY + "/invitations/" + link + "/renew", "carol", null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(get(FAMILY + "/invitations", "carol").body()).doesNotContain(link.toString());
        assertThat(get(FAMILY + "/invitations", "alice").body())
                .contains(link.toString())
                .contains("PENDING");
    }

    @Test
    void anotherFamilysAdminCannotRemoveAMemberOfThisFamily() throws Exception {
        assertThat(call("DELETE", FAMILY + "/members/" + bobId, "carol", null).statusCode())
                .isEqualTo(404);
        assertThat(get(FAMILY, "bob").statusCode()).isEqualTo(200);
    }

    @Test
    void anotherFamilysAdminCannotChangeTheRoleOfAMemberOfThisFamily() throws Exception {
        assertThat(call("PUT", FAMILY + "/members/" + bobId + "/role", "carol", "{\"role\":\"FAMILY_ADMIN\"}")
                        .statusCode())
                .isEqualTo(404);
        assertThat(json(get(FAMILY, "bob")).get("role").asText()).isEqualTo("FAMILY_MEMBER");
    }

    @Test
    void renamingChangesOnlyTheCallersOwnFamily() throws Exception {
        assertThat(call("PATCH", FAMILY, "carol", "{\"name\":\"Renamed\"}").statusCode())
                .isEqualTo(200);

        assertThat(json(get(FAMILY, "carol")).get("name").asText()).isEqualTo("Renamed");
        assertThat(json(get(FAMILY, "alice")).get("name").asText()).isEqualTo("Family A");
    }

    @Test
    void theOperatorCannotRemoveAMemberThroughTheWrongFamily() throws Exception {
        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + familyB + "/members/" + bobId, "operator", null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + UUID.randomUUID() + "/members/" + bobId, "operator", null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(get(FAMILY, "bob").statusCode()).isEqualTo(200);
    }

    @Test
    void aMemberWhoIsNotAdminCannotManageAnything() throws Exception {
        UUID link = createMemberLink("alice");

        assertThat(call("POST", FAMILY + "/invitations", "bob", "{}").statusCode())
                .isEqualTo(403);
        assertThat(get(FAMILY + "/members", "bob").statusCode()).isEqualTo(403);
        assertThat(get(FAMILY + "/invitations", "bob").statusCode()).isEqualTo(403);
        assertThat(call("DELETE", FAMILY + "/invitations/" + link, "bob", null).statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", FAMILY + "/members/" + bobId, "bob", null).statusCode())
                .isEqualTo(403);
        assertThat(call("PUT", FAMILY + "/members/" + bobId + "/role", "bob", "{\"role\":\"FAMILY_ADMIN\"}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("PATCH", FAMILY, "bob", "{\"name\":\"Mine\"}").statusCode())
                .isEqualTo(403);
    }

    @Test
    void peopleWhoAreNotTheOperatorCannotUseOperatorEndpoints() throws Exception {
        assertThat(get(OPERATOR_FAMILIES, "alice").statusCode()).isEqualTo(403);
        assertThat(get(OPERATOR_FAMILIES + "/" + familyA, "alice").statusCode()).isEqualTo(403);
        assertThat(call("POST", OPERATOR_FAMILIES, "alice", "{\"name\":\"Mine\"}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("POST", OPERATOR_FAMILIES + "/" + familyB + "/invitations", "alice", "{}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + familyA + "/members/" + bobId, "alice", null)
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", OPERATOR_FAMILIES + "/" + familyA + "/members/" + bobId, "bob", null)
                        .statusCode())
                .isEqualTo(403);
    }

    @Test
    void aPersonWithoutAFamilyGetsNotFoundNotSomeoneElsesFamily() throws Exception {
        HttpResponse<String> response = get(FAMILY, "operator");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain("Family A").doesNotContain("Family B");
    }

    @Test
    void withoutCredentialsEveryFamilyEndpointIsRefused() throws Exception {
        assertThat(get(FAMILY).statusCode()).isEqualTo(401);
        assertThat(get(FAMILY + "/members").statusCode()).isEqualTo(401);
        assertThat(sendWithBearer("PATCH", FAMILY, "not-a-token", "{\"name\":\"X\"}")
                        .statusCode())
                .isEqualTo(401);
        assertThat(get(OPERATOR_FAMILIES).statusCode()).isEqualTo(401);
    }

    @Test
    void theOperatorSeesNamesAndRolesButNoContactDetails() throws Exception {
        String detail = get(OPERATOR_FAMILIES + "/" + familyA, "operator").body();

        assertThat(detail).contains("Family A", "Alice Example", "FAMILY_ADMIN").doesNotContain("@poshan.test");
    }
}
