package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Keeps {@code poshan-web/openapi.json} equal to what the running API publishes, so the web app's types
 * (generated from that file) can never describe an API that no longer exists. After changing an endpoint run
 * {@code ./gradlew test --tests '*OpenApiDocumentIT' -Dopenapi.update=true} and then {@code npm run api:types}.
 *
 * <p>The commercial service is switched on here, so the file describes every endpoint; in the family pilot those of
 * the commercial service answer 404.
 */
@TestPropertySource(properties = "poshan.commercial.enabled=true")
class OpenApiDocumentIT extends IntegrationTest {

    private static final Path DOCUMENT = Path.of("..", "poshan-web", "openapi.json");

    private final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    @Test
    void theCommittedDescriptionMatchesTheApi() throws Exception {
        String token = accessToken(REALM, "alice", "alice-test-only");
        JsonNode published =
                jsonMapper.readTree(getWithBearer("/api/v1/openapi", token).body());
        // The server address differs on every run and says nothing about the API.
        ((ObjectNode) published).remove("servers");
        String expected = jsonMapper.writeValueAsString(published) + "\n";

        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(DOCUMENT, expected);
        }

        assertThat(Files.readString(DOCUMENT))
                .as("poshan-web/openapi.json is out of date; regenerate it as described on this class")
                .isEqualTo(expected);
    }
}
