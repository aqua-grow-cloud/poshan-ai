package com.poshanai.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class UserAccountIT extends IntegrationTest {

    private static final String ME = "/api/v1/me";
    private static final Pattern USER_ID = Pattern.compile("\"userId\":\"([0-9a-f-]{36})\"");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void firstRequestCreatesTheAccountAndLaterRequestsReuseIt() throws Exception {
        String token = accessToken(REALM, "alice", "alice-test-only");

        String first = userId(getWithBearer(ME, token));
        String second = userId(getWithBearer(ME, token));

        assertThat(second).isEqualTo(first);
        assertThat(UUID.fromString(first).version()).isEqualTo(7);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM identity.user_account WHERE lower(email) = 'alice@poshan.test'",
                        Integer.class))
                .isEqualTo(1);
    }

    @Test
    void simultaneousFirstRequestsStillCreateOneAccount() throws Exception {
        String token = accessToken(REALM, "bob", "bob-test-only");
        Callable<String> call = () -> userId(getWithBearer(ME, token));

        try (var pool = Executors.newFixedThreadPool(6)) {
            List<String> ids = pool.invokeAll(java.util.Collections.nCopies(6, call)).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .toList();
            assertThat(ids).containsOnly(ids.get(0));
        }
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM identity.user_account WHERE lower(email) = 'bob@poshan.test'",
                        Integer.class))
                .isEqualTo(1);
    }

    @Test
    void operatorFlagFollowsTheKeycloakRole() throws Exception {
        HttpResponse<String> operator = getWithBearer(ME, accessToken(REALM, "operator", "operator-test-only"));
        HttpResponse<String> alice = getWithBearer(ME, accessToken(REALM, "alice", "alice-test-only"));

        assertThat(operator.body()).contains("\"operator\":true");
        assertThat(alice.body()).contains("\"operator\":false");
    }

    @Test
    void disabledAccountIsRefused() throws Exception {
        String token = accessToken(REALM, "alice", "alice-test-only");
        getWithBearer(ME, token);
        jdbcTemplate.update(
                "UPDATE identity.user_account SET status = 'DISABLED' WHERE lower(email) = 'alice@poshan.test'");
        try {
            assertThat(getWithBearer(ME, token).statusCode()).isEqualTo(403);
        } finally {
            jdbcTemplate.update(
                    "UPDATE identity.user_account SET status = 'ACTIVE' WHERE lower(email) = 'alice@poshan.test'");
        }
    }

    private static String userId(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher matcher = USER_ID.matcher(response.body());
        assertThat(matcher.find()).as(response.body()).isTrue();
        return matcher.group(1);
    }
}
