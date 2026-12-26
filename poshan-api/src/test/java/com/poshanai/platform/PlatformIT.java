package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class PlatformIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void healthIsPublicAndUp() throws Exception {
        HttpResponse<String> response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void healthDoesNotLeakComponentDetails() throws Exception {
        assertThat(get("/actuator/health").body()).doesNotContain("components").doesNotContain("PostgreSQL");
    }

    @Test
    void versionIsPublicAndReportsADevelopmentBuildOutsideTheReleasePipeline() throws Exception {
        HttpResponse<String> response = get("/api/v1/version");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .isEqualTo("{\"version\":\"dev\",\"commit\":\"unknown\",\"commercial\":false,\"beta\":false}");
    }

    @Test
    void askingForTheVersionDoesNotStartASession() throws Exception {
        assertThat(get("/api/v1/version").headers().allValues("set-cookie"))
                .noneMatch(cookie -> cookie.startsWith("POSHAN_SESSION"));
    }

    @Test
    void otherActuatorEndpointsAreNotReachable() throws Exception {
        assertThat(get("/actuator/env").statusCode()).isEqualTo(401);
        assertThat(get("/actuator/beans").statusCode()).isEqualTo(401);
    }

    @Test
    void everyMigrationOnTheClasspathAppliedSuccessfully() throws Exception {
        int onClasspath = new org.springframework.core.io.support.PathMatchingResourcePatternResolver()
                .getResources("classpath:db/migration/V*.sql")
                .length;
        Integer applied = jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where success and version is not null", Integer.class);
        Integer failed = jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where not success", Integer.class);

        assertThat(applied).isEqualTo(onClasspath);
        assertThat(failed).isZero();
    }

    @Test
    void publicSchemaContainsOnlySessionTables() {
        var tables = jdbcTemplate.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public' order by 1",
                String.class);

        assertThat(tables)
                .containsExactlyInAnyOrder("flyway_schema_history", "spring_session", "spring_session_attributes");
    }
}
