package com.poshanai.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.CommercialIntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Delivery addresses: private to their owner, and a change never reaches a locked week. */
class AddressIT extends CommercialIntegrationTest {

    private static final String ADDRESSES = "/api/v1/me/addresses";

    @Autowired
    private AddressStore addressStore;

    private UUID area;

    @BeforeEach
    void anOpenArea() throws Exception {
        area = area("Stuttgart", "70173", "70174");
        openAnyway(area);
    }

    @Test
    void theFirstAddressCountsAtOnceAndOnlyItsOwnerSeesIt() throws Exception {
        JsonNode saved = ok("PUT", ADDRESSES, "alice", address("70173"));

        assertThat(saved.get("verified").asBoolean()).isTrue();
        assertThat(saved.get("covered").asBoolean()).isTrue();
        assertThat(ok("GET", ADDRESSES, "alice", null)).hasSize(1);
        assertThat(ok("GET", ADDRESSES, "bob", null)).isEmpty();
        assertThat(get(ADDRESSES).statusCode()).isEqualTo(401);
    }

    @Test
    void aChangeAfterTheLockLeavesTheLockedWeekAlone() throws Exception {
        clock.set(Instant.parse("2027-01-13T08:00:00Z")); // Wednesday
        ok("PUT", ADDRESSES, "alice", address("70173"));
        clock.set(Instant.parse("2027-01-14T11:00:00Z")); // Thursday 12:00 in Berlin: the next week is locked

        JsonNode changed = ok("PUT", ADDRESSES, "alice", address("70174"));

        assertThat(changed.get("validFromWeek").asText()).isEqualTo("2027-01-25");
        UUID alice = userId("alice");
        assertThat(addressStore
                        .forWeek(alice, LocalDate.of(2027, 1, 18))
                        .orElseThrow()
                        .postcode())
                .isEqualTo("70173");
        assertThat(addressStore
                        .forWeek(alice, LocalDate.of(2027, 1, 25))
                        .orElseThrow()
                        .postcode())
                .isEqualTo("70174");
    }

    @Test
    void anAddressOutsideOurAreasIsSavedAsNotCovered() throws Exception {
        assertThat(ok("PUT", ADDRESSES, "alice", address("10115"))
                        .get("covered")
                        .asBoolean())
                .isFalse();
    }

    @Test
    void anAddressThatDoesNotExistOrAWrongPhoneNumberIsRefused() throws Exception {
        Map<String, Object> unknown = address("70173");
        unknown.put("street", "Unknown road");
        assertThat(status("PUT", ADDRESSES, "alice", unknown)).isEqualTo(400);
        Map<String, Object> noPhone = address("70173");
        noPhone.put("phone", "call me");
        assertThat(status("PUT", ADDRESSES, "alice", noPhone)).isEqualTo(400);
    }
}
