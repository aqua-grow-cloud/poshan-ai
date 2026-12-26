package com.poshanai.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.support.CommercialIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Colleagues: invited by an owner, and limited to the kitchens they work in. */
class OrganisationStaffIT extends CommercialIntegrationTest {

    private UUID organisation;
    private UUID west;
    private UUID east;

    @Autowired
    private KitchenService kitchenService;

    @Autowired
    private UserAccountService userAccountService;

    @BeforeEach
    void twoKitchens() throws Exception {
        area("Stuttgart", "70173");
        organisation = organisation("alice", "KITCHEN", "Kitchens");
        west = approvedKitchen("alice", organisation, "West", "70173");
        east = kitchen("alice", organisation, "East", "70173");
    }

    @Test
    void anInvitedColleagueReachesOnlyTheirKitchen() throws Exception {
        invite("bob", Set.of(west));
        String token = tokenFor("bob");
        // A forwarded link does not let anybody else in.
        assertThat(accept("carol", token)).isEqualTo(404);
        assertThat(accept("bob", token)).isEqualTo(204);
        assertThat(accept("bob", token)).isEqualTo(404);

        JsonNode kitchens = ok("GET", path("/kitchens"), "bob", null);
        assertThat(kitchens).hasSize(1);
        assertThat(uuid(kitchens.get(0), "id")).isEqualTo(west);
        AccountView bob = userAccountService.findActive(userId("bob")).orElseThrow();
        assertThat(kitchenService.requireAccess(bob, west).mayAcceptWork()).isFalse();
        assertThat(kitchenService.requireAccess(bob, west).mayHandleFood()).isFalse();
        assertThatThrownBy(() -> kitchenService.requireAccess(bob, east)).isInstanceOf(ResourceNotFoundException.class);

        ok("POST", path("/hygiene-confirmation"), "bob", null);
        ok(
                "PUT",
                path("/members/" + userId("bob") + "/access"),
                "alice",
                Map.of("mayAcceptWork", true, "kitchenIds", List.of(west, east)));
        assertThat(kitchenService.requireAccess(bob, east).mayAcceptWork()).isTrue();
        assertThat(kitchenService.requireAccess(bob, east).mayHandleFood()).isTrue();

        ok("DELETE", path("/members/" + userId("bob")), "alice", null);
        assertThatThrownBy(() -> kitchenService.requireAccess(bob, west)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aColleagueSeesTheirOwnRights() throws Exception {
        invite("bob", Set.of(west));
        accept("bob", tokenFor("bob"));
        assertOwnRights("bob", false, false);

        ok("POST", path("/hygiene-confirmation"), "bob", null);
        ok(
                "PUT",
                path("/members/" + userId("bob") + "/access"),
                "alice",
                Map.of("mayAcceptWork", true, "kitchenIds", List.of(west)));
        assertOwnRights("bob", true, true);
        // An owner may always accept work, without being given the right.
        assertOwnRights("alice", true, false);
        assertThat(ok("GET", "/api/v1/organisations", "carol", null)).isEmpty();
    }

    @Test
    void onlyAnOwnerSeesWhatColleaguesMayDo() throws Exception {
        invite("bob", Set.of(west));
        accept("bob", tokenFor("bob"));
        ok("POST", path("/hygiene-confirmation"), "bob", null);

        JsonNode team = ok("GET", path("/members"), "alice", null);
        assertThat(team).hasSize(2);
        JsonNode alice = team.get(0);
        assertThat(alice.get("role").asString()).isEqualTo("OWNER");
        assertThat(alice.get("mayAcceptWork").asBoolean()).isTrue();
        assertThat(alice.get("hygieneConfirmed").asBoolean()).isFalse();
        JsonNode bob = team.get(1);
        assertThat(uuid(bob, "userId")).isEqualTo(userId("bob"));
        assertThat(bob.get("mayAcceptWork").asBoolean()).isFalse();
        assertThat(bob.get("hygieneConfirmed").asBoolean()).isTrue();
        assertThat(bob.get("kitchenIds")).hasSize(1);
        assertThat(bob.get("kitchenIds").get(0).asString()).isEqualTo(west.toString());

        assertThat(status("GET", path("/members"), "bob", null)).isEqualTo(403);
        assertThat(status("GET", path("/members"), "carol", null)).isEqualTo(404);
    }

    private void assertOwnRights(String user, boolean mayAcceptWork, boolean hygieneConfirmed) throws Exception {
        JsonNode mine = ok("GET", "/api/v1/organisations", user, null);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("mayAcceptWork").asBoolean()).isEqualTo(mayAcceptWork);
        assertThat(mine.get(0).get("hygieneConfirmed").asBoolean()).isEqualTo(hygieneConfirmed);
    }

    @Test
    void anInvitationEndsAfterSevenDaysOrWhenWithdrawn() throws Exception {
        invite("bob", Set.of(west));
        String token = tokenFor("bob");
        clock.set(Instant.now().plus(Duration.ofDays(8)));
        assertThat(accept("bob", token)).isEqualTo(404);
        clock.useRealTime();

        UUID invitation = uuid(ok("GET", path("/invitations"), "alice", null).get(0), "id");
        ok("DELETE", path("/invitations/" + invitation), "alice", null);
        assertThat(accept("bob", token)).isEqualTo(404);
    }

    @Test
    void staffCannotManageStaffAndTheLastOwnerStays() throws Exception {
        invite("bob", Set.of(west));
        accept("bob", tokenFor("bob"));

        assertThat(status("POST", path("/invitations"), "bob", invitation("carol", Set.of())))
                .isEqualTo(403);
        assertThat(status("GET", path("/verifications"), "bob", null)).isEqualTo(403);
        assertThat(status("DELETE", path("/members/" + userId("alice")), "bob", null))
                .isEqualTo(403);
        assertThat(status("DELETE", path("/members/" + userId("alice")), "alice", null))
                .isEqualTo(409);
    }

    @Test
    void anOutsiderFindsNothingAndForeignKitchensCannotBeGivenAway() throws Exception {
        assertThat(status("GET", path("/invitations"), "carol", null)).isEqualTo(404);
        assertThat(status("POST", path("/invitations"), "carol", invitation("carol", Set.of())))
                .isEqualTo(404);
        assertThat(status("GET", path("/kitchens"), "carol", null)).isEqualTo(404);
        assertThat(status("GET", path("/availability"), "carol", null)).isEqualTo(404);
        assertThat(status("PUT", path("/availability"), "carol", Map.of("slots", List.of())))
                .isEqualTo(404);
        assertThat(status("POST", path("/hygiene-confirmation"), "carol", null)).isEqualTo(404);

        UUID others = organisation("dave", "KITCHEN", "Other");
        UUID foreign = kitchen("dave", others, "Foreign", "70173");
        assertThat(status("POST", path("/invitations"), "alice", invitation("bob", Set.of(foreign))))
                .isEqualTo(404);
    }

    @Test
    void financeStaffSeeTheListOfPartnersButChangeNothing() throws Exception {
        String partners = "/api/v1/operator/organisations";
        permit("dave", "OPERATIONS");
        assertThat(status("GET", partners, "dave", null)).isEqualTo(403);
        permit("bob", "FINANCE");
        assertThat(ok("GET", partners, "bob", null).toString()).contains("Kitchens");
        assertThat(status("GET", partners + "/" + organisation, "bob", null)).isEqualTo(403);
        assertThat(status(
                        "POST",
                        partners,
                        "bob",
                        Map.of("market", "DE", "type", "KITCHEN", "name", "Mine", "ownerEmail", email("bob"))))
                .isEqualTo(403);
    }

    private String path(String rest) {
        return "/api/v1/organisations/" + organisation + rest;
    }

    private void invite(String user, Set<UUID> kitchens) throws Exception {
        ok("POST", path("/invitations"), "alice", invitation(user, kitchens));
    }

    private static Map<String, Object> invitation(String user, Set<UUID> kitchens) {
        return Map.of("email", email(user), "role", "STAFF", "mayAcceptWork", false, "kitchenIds", kitchens);
    }

    private int accept(String user, String token) throws Exception {
        return status("POST", "/api/v1/organisations/invitations/accept", user, Map.of("token", token));
    }

    private String tokenFor(String user) throws Exception {
        Matcher matcher = Pattern.compile("#(\\S+)")
                .matcher(mailer.await(email(user), "Invitation").text());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
