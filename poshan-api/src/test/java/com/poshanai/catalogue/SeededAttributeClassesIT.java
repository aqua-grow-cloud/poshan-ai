package com.poshanai.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/** The starter classes. The migration already ran, but every test starts from an empty catalogue, so it is run again. */
class SeededAttributeClassesIT extends CatalogueIntegrationTest {

    @Test
    void theStarterClassesHangUnderAllMealsAndRunningTheScriptAgainChangesNothing() throws Exception {
        String script = new ClassPathResource("db/migration/V13__seed_attribute_classes.sql")
                .getContentAsString(StandardCharsets.UTF_8);

        jdbcTemplate.execute(script);
        jdbcTemplate.execute(script);

        assertThat(jdbcTemplate.queryForList(
                        "SELECT c.name || ':' || a.kind || ':' || count(o.id) FROM catalogue.attribute_class c"
                                + " JOIN catalogue.attribute a ON a.class_id = c.id"
                                + " JOIN catalogue.attribute_option o ON o.attribute_id = a.id"
                                + " GROUP BY c.name, a.kind ORDER BY c.name",
                        String.class))
                .isEqualTo(List.of("Rich in:MULTI:6", "Season:SINGLE:4", "Suited for:MULTI:9"));
        assertThat(count("SELECT count(*) FROM catalogue.category")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM catalogue.attribute_class_category k"
                        + " JOIN catalogue.category c ON c.id = k.category_id WHERE c.name = 'All meals'"
                        + " AND c.parent_id IS NULL"))
                .isEqualTo(3);
    }

    @Test
    void anExistingClassOfTheSameNameAndAnExistingRootAreLeftAlone() throws Exception {
        jdbcTemplate.update("INSERT INTO catalogue.category (id, name, created_at, updated_at)"
                + " VALUES (gen_random_uuid(), 'all meals', now(), now())");
        jdbcTemplate.update("INSERT INTO catalogue.attribute_class (id, name, created_at, updated_at)"
                + " VALUES (gen_random_uuid(), 'season', now(), now())");
        String script = new ClassPathResource("db/migration/V13__seed_attribute_classes.sql")
                .getContentAsString(StandardCharsets.UTF_8);

        jdbcTemplate.execute(script);

        assertThat(count("SELECT count(*) FROM catalogue.category")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM catalogue.attribute_class")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM catalogue.attribute a JOIN catalogue.attribute_class c"
                        + " ON c.id = a.class_id WHERE lower(c.name) = 'season'"))
                .isZero();
    }
}
