package com.poshanai.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.platform.PoshanProperties;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The Ollama provider against a stub of its API: no model, no network. */
@ExtendWith(OutputCaptureExtension.class)
class OllamaPlanSuggesterTest {

    private static final UUID JEERA = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID ALOO = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID PEANUT = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
    private static final UUID SESAME = UUID.fromString("00000000-0000-4000-8000-0000000000b1");

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private HttpServer server;
    private final AtomicReference<String> seenBody = new AtomicReference<>();
    private final AtomicReference<String> seenPath = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String answer = "";
    private volatile String tags = "{\"models\":[{\"name\":\"qwen3:1.7b\"}]}";

    @BeforeEach
    void startStub() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/tags", exchange -> reply(exchange, 200, tags));
        server.createContext("/api/chat", exchange -> {
            seenPath.set(exchange.getRequestURI().getPath());
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            reply(exchange, status, answer);
        });
        server.start();
    }

    private static void reply(com.sun.net.httpserver.HttpExchange exchange, int code, String text)
            throws java.io.IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(code, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    private OllamaPlanSuggester suggester() {
        PoshanProperties properties = new PoshanProperties(
                "http://localhost:5173",
                new PoshanProperties.Keycloak("poshan", "http://kc", "http://kc", "poshan-admin", "secret"),
                new PoshanProperties.Build("dev", "unknown"),
                new PoshanProperties.Ai(
                        PoshanProperties.Ai.Provider.OLLAMA,
                        "qwen3:1.7b",
                        null,
                        "http://localhost:" + server.getAddress().getPort(),
                        "unused",
                        5,
                        2,
                        5),
                new PoshanProperties.Commercial(
                        false,
                        "x@poshan.test",
                        PoshanProperties.Commercial.AddressLookup.DISABLED,
                        PoshanProperties.Commercial.PaymentProvider.DISABLED,
                        "unused",
                        java.time.Duration.ofMinutes(1)));
        return new OllamaPlanSuggester(properties, jsonMapper);
    }

    private static PlanRequest request(String problem) {
        return new PlanRequest(
                List.of(
                        new PlanCandidate(JEERA, "Jeera rice", "North Indian", 25, List.of("vegetarian")),
                        new PlanCandidate(ALOO, "Aloo chana", "North Indian", 35, List.of("vegan"))),
                List.of(LocalDate.parse("2026-11-17")),
                List.of("LUNCH", "DINNER"),
                2,
                problem);
    }

    private static String chat(String contentJson) {
        return "{\"model\":\"qwen3:1.7b\",\"message\":{\"role\":\"assistant\",\"content\":"
                + JsonMapper.builder().build().writeValueAsString(contentJson) + "},\"done\":true}";
    }

    @Test
    void sendsOneNonStreamingRequestWithoutThinkingAndALabelledSchema() throws Exception {
        answer = chat("{\"2026-11-17 LUNCH\":\"R2\",\"2026-11-17 DINNER\":\"R1\"}");

        List<PlanPick> picks = suggester().suggest(request(null));

        assertThat(seenPath.get()).isEqualTo("/api/chat");
        JsonNode body = jsonMapper.readTree(seenBody.get());
        assertThat(body.get("model").asString()).isEqualTo("qwen3:1.7b");
        assertThat(body.get("stream").asBoolean()).isFalse();
        assertThat(body.get("think").asBoolean()).isFalse();
        assertThat(body.get("options").get("num_ctx").asInt()).isPositive();
        JsonNode format = body.get("format");
        assertThat(format.get("required").toString()).isEqualTo("[\"2026-11-17 LUNCH\",\"2026-11-17 DINNER\"]");
        assertThat(format.get("properties").get("2026-11-17 LUNCH").get("enum").toString())
                .isEqualTo("[\"R1\",\"R2\"]");
        String prompt = seenBody.get();
        assertThat(prompt).contains("Jeera rice").contains("North Indian").doesNotContain(JEERA.toString());
        assertThat(picks)
                .containsExactly(
                        new PlanPick(LocalDate.parse("2026-11-17"), "LUNCH", ALOO),
                        new PlanPick(LocalDate.parse("2026-11-17"), "DINNER", JEERA));
    }

    @Test
    void aLabelThatIsNotARecipeIsAFailedAttempt() {
        answer = chat("{\"2026-11-17 LUNCH\":\"R9\",\"2026-11-17 DINNER\":\"R1\"}");

        assertThatThrownBy(() -> suggester().suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
    }

    @Test
    void anAnswerThatIsNotJsonIsAFailedAttempt() {
        answer = chat("Sure! Here is your plan");

        assertThatThrownBy(() -> suggester().suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
    }

    @Test
    void aRefusedAnswerIsToldToTheModelOnTheRetry() throws Exception {
        answer = chat("{\"2026-11-17 LUNCH\":\"R1\",\"2026-11-17 DINNER\":\"R2\"}");

        suggester().suggest(request("Recipe used three times."));

        assertThat(seenBody.get()).contains("Your previous answer was refused: Recipe used three times.");
    }

    @Test
    void onlyTheFirstEightyRecipesAreSent() throws Exception {
        List<PlanCandidate> many = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add(new PlanCandidate(UUID.randomUUID(), "Dish " + i, "Any", 20, List.of()));
        }
        answer = chat("{\"2026-11-17 LUNCH\":\"R1\"}");

        suggester().suggest(new PlanRequest(many, List.of(LocalDate.parse("2026-11-17")), List.of("LUNCH"), 2, null));

        JsonNode recipes = jsonMapper
                .readTree(seenBody.get())
                .get("format")
                .get("properties")
                .get("2026-11-17 LUNCH")
                .get("enum");
        assertThat(recipes.size()).isEqualTo(OllamaPlanSuggester.MAX_CANDIDATES);
    }

    @Test
    void aMissingSlotIsAFailedAttempt() {
        answer = chat("{\"2026-11-17 LUNCH\":\"R1\"}");

        assertThatThrownBy(() -> suggester().suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
    }

    @Test
    void swapsMapLabelsBackAndNullLeavesTheIngredientOut() throws Exception {
        answer = chat("{\"I1\":\"O1\",\"I2\":null}");
        AdaptationRequest request = new AdaptationRequest(
                "Pad thai",
                List.of(
                        new AdaptationRequest.Line(PEANUT, "Peanut", BigDecimal.TEN),
                        new AdaptationRequest.Line(SESAME, "Sesame", BigDecimal.ONE)),
                List.of(new AdaptationRequest.Option(JEERA, "Cumin")),
                null);

        List<SwapPick> swaps = suggester().suggestSwaps(request);

        assertThat(swaps).containsExactly(new SwapPick(PEANUT, JEERA), new SwapPick(SESAME, null));
        JsonNode format = jsonMapper.readTree(seenBody.get()).get("format");
        assertThat(format.get("required").toString()).isEqualTo("[\"I1\",\"I2\"]");
        assertThat(format.get("properties").get("I1").get("enum").toString()).isEqualTo("[\"O1\",null]");
    }

    @Test
    void aSwapToAnUnknownLabelIsAFailedAttempt() {
        answer = chat("{\"I1\":\"O7\"}");
        AdaptationRequest request = new AdaptationRequest(
                "Pad thai",
                List.of(new AdaptationRequest.Line(PEANUT, "Peanut", BigDecimal.TEN)),
                List.of(new AdaptationRequest.Option(JEERA, "Cumin")),
                null);

        assertThatThrownBy(() -> suggester().suggestSwaps(request)).isInstanceOf(PlanSuggestionException.class);
    }

    @Test
    void aRefusalIsLoggedWithTheServersReasonAndNeverTheRecipes(CapturedOutput output) {
        status = 404;
        answer = "{\"error\":\"model 'qwen3:1.7b' not found\"}";

        assertThatThrownBy(() -> suggester().suggest(request(null)))
                .isInstanceOf(PlanSuggestionException.class)
                .hasMessageContaining("404");

        assertThat(output.getAll()).contains("model 'qwen3:1.7b' not found").doesNotContain("Jeera rice");
    }

    @Test
    void unreachableServerIsAFailedAttempt() {
        OllamaPlanSuggester suggester = suggester();
        server.stop(0);

        assertThatThrownBy(() -> suggester.suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
        assertThat(suggester.available()).isFalse();
    }

    @Test
    void availableOnlyWhenTheModelHasBeenDownloaded() {
        assertThat(suggester().available()).isTrue();

        tags = "{\"models\":[]}";
        assertThat(suggester().available()).isFalse();
    }
}
