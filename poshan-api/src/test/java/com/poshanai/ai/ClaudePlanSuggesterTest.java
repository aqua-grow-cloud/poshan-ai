package com.poshanai.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.platform.PoshanProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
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

/** The Claude provider against a stub of the Messages API: no key, no network, no cost. */
@ExtendWith(OutputCaptureExtension.class)
class ClaudePlanSuggesterTest {

    private static final String KEY = "sk-test-key-123";
    private static final UUID JEERA = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID ALOO = UUID.fromString("00000000-0000-4000-8000-000000000002");

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private HttpServer server;
    private final AtomicReference<String> seenBody = new AtomicReference<>();
    private final AtomicReference<com.sun.net.httpserver.Headers> seenHeaders = new AtomicReference<>();
    private final AtomicReference<String> seenPath = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String answer = "";

    @BeforeEach
    void startStub() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            seenPath.set(exchange.getRequestURI().getPath());
            seenHeaders.set(exchange.getRequestHeaders());
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    private ClaudePlanSuggester suggester(String apiKey) {
        PoshanProperties properties = new PoshanProperties(
                "http://localhost:5173",
                new PoshanProperties.Keycloak("poshan", "http://kc", "http://kc", "poshan-admin", "secret"),
                new PoshanProperties.Build("dev", "unknown"),
                new PoshanProperties.Ai(
                        PoshanProperties.Ai.Provider.CLAUDE,
                        "claude-haiku-5-5",
                        apiKey,
                        "http://localhost:" + server.getAddress().getPort(),
                        "2026-10-21",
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
        return new ClaudePlanSuggester(properties, jsonMapper);
    }

    private static PlanRequest request(String problem) {
        return new PlanRequest(
                List.of(
                        new PlanCandidate(JEERA, "Jeera rice", "North Indian", 25, List.of("vegetarian")),
                        new PlanCandidate(ALOO, "Aloo chana", "North Indian", 35, List.of("vegan", "vegetarian"))),
                List.of(LocalDate.parse("2026-11-17")),
                List.of("LUNCH"),
                2,
                problem);
    }

    private static String toolAnswer(String picksJson) {
        return "{\"id\":\"msg_1\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-haiku-5-5\","
                + "\"stop_reason\":\"tool_use\",\"content\":[{\"type\":\"tool_use\",\"id\":\"toolu_1\","
                + "\"name\":\"submit_plan\",\"input\":{\"picks\":" + picksJson + "}}]}";
    }

    @Test
    void sendsOneMessagesRequestWithTheKeyTheVersionAndOnlyTheToolAndTheRecipes() throws Exception {
        answer = toolAnswer("[{\"date\":\"2026-11-17\",\"slot\":\"LUNCH\",\"recipeId\":\"" + ALOO + "\"}]");

        List<PlanPick> picks = suggester(KEY).suggest(request(null));

        assertThat(seenPath.get()).isEqualTo("/v1/messages");
        assertThat(seenHeaders.get().getFirst("x-api-key")).isEqualTo(KEY);
        assertThat(seenHeaders.get().getFirst("anthropic-version")).isEqualTo("2026-10-21");
        JsonNode body = jsonMapper.readTree(seenBody.get());
        assertThat(body.get("model").asString()).isEqualTo("claude-haiku-5-5");
        assertThat(body.get("max_tokens").asInt()).isPositive();
        assertThat(body.get("tools").size()).isEqualTo(1);
        assertThat(body.get("tools").get(0).get("name").asString()).isEqualTo("submit_plan");
        assertThat(body.get("tools")
                        .get(0)
                        .get("input_schema")
                        .get("properties")
                        .get("picks")
                        .get("items")
                        .get("properties")
                        .get("slot")
                        .get("enum")
                        .toString())
                .isEqualTo("[\"LUNCH\"]");
        String prompt = body.get("messages").get(0).get("content").asString();
        assertThat(prompt)
                .contains(JEERA.toString())
                .contains("Jeera rice")
                .contains("North Indian")
                .contains("2026-11-17");
        assertThat(picks).containsExactly(new PlanPick(LocalDate.parse("2026-11-17"), "LUNCH", ALOO));
    }

    @Test
    void aRefusedAnswerIsToldToTheModelOnTheRetry() throws Exception {
        answer = toolAnswer("[]");

        suggester(KEY).suggest(request("You did not choose any recipe."));

        assertThat(seenBody.get()).contains("Your previous answer was refused: You did not choose any recipe.");
    }

    @Test
    void anAnswerWithoutTheToolCallIsAFailure() {
        answer = "{\"content\":[{\"type\":\"text\",\"text\":\"Here are some ideas\"}],\"stop_reason\":\"end_turn\"}";

        assertThatThrownBy(() -> suggester(KEY).suggest(request(null)))
                .isInstanceOf(PlanSuggestionException.class)
                .hasMessageContaining("did not submit a plan");
    }

    @Test
    void aPickThatIsNotADayAnSlotAndAnIdIsAFailure() {
        answer = toolAnswer("[{\"date\":\"someday\",\"slot\":\"LUNCH\",\"recipeId\":\"not-an-id\"}]");

        assertThatThrownBy(() -> suggester(KEY).suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
    }

    @Test
    void errorsAreFailuresWhoseExceptionNamesOnlyTheStatus() {
        for (int code : new int[] {401, 429, 500, 529}) {
            status = code;
            answer = "{\"type\":\"error\",\"error\":{\"type\":\"x\",\"message\":\"echo of " + KEY + "\"}}";

            assertThatThrownBy(() -> suggester(KEY).suggest(request(null)))
                    .isInstanceOf(PlanSuggestionException.class)
                    .hasMessageContaining(String.valueOf(code))
                    .hasMessageNotContaining(KEY)
                    .hasMessageNotContaining("echo");
        }
    }

    @Test
    void theLogSaysWhyTheProviderRefusedButNeverShowsTheKey(CapturedOutput output) {
        status = 400;
        answer = "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\","
                + "\"message\":\"Your credit balance is too low. Key " + KEY + " was used.\"}}";

        assertThatThrownBy(() -> suggester(KEY).suggest(request(null))).isInstanceOf(PlanSuggestionException.class);

        assertThat(output.getAll())
                .contains("status 400")
                .contains("invalid_request_error")
                .contains("credit balance is too low")
                .contains("[key]")
                .doesNotContain(KEY);
    }

    @Test
    void anErrorWithoutAReadableBodyIsLoggedAsSuch(CapturedOutput output) {
        status = 502;
        answer = "<html>Bad gateway</html>";

        assertThatThrownBy(() -> suggester(KEY).suggest(request(null))).isInstanceOf(PlanSuggestionException.class);

        assertThat(output.getAll())
                .contains("status 502")
                .contains("no reason given")
                .doesNotContain("Bad gateway");
    }

    @Test
    void anUnreachableProviderIsAFailure() {
        server.stop(0);

        assertThatThrownBy(() -> suggester(KEY).suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
    }

    @Test
    void withoutAKeyItIsNotAvailableAndSendsNothing() {
        ClaudePlanSuggester withoutKey = suggester("");

        assertThat(withoutKey.available()).isFalse();
        assertThatThrownBy(() -> withoutKey.suggest(request(null))).isInstanceOf(PlanSuggestionException.class);
        assertThat(seenBody.get()).isNull();
        assertThat(suggester(KEY).available()).isTrue();
        assertThat(suggester(KEY).provider()).isEqualTo("claude");
    }

    private static AdaptationRequest adaptation(String problem) {
        return new AdaptationRequest(
                "Jeera rice",
                List.of(new AdaptationRequest.Line(JEERA, "Ghee", new java.math.BigDecimal("15"))),
                List.of(
                        new AdaptationRequest.Option(ALOO, "Rapeseed oil"),
                        new AdaptationRequest.Option(UUID.fromString("00000000-0000-4000-8000-000000000003"), "Tofu")),
                problem);
    }

    private static String swapsAnswer(String swapsJson) {
        return "{\"content\":[{\"type\":\"tool_use\",\"id\":\"toolu_2\",\"name\":\"submit_swaps\","
                + "\"input\":{\"swaps\":" + swapsJson + "}}],\"stop_reason\":\"tool_use\"}";
    }

    @Test
    void forSwapsItSendsTheRecipeTheConflictingIngredientsAndTheAllowedReplacementsAndNothingElse() throws Exception {
        answer = swapsAnswer("[{\"ingredientId\":\"" + JEERA + "\",\"replacementId\":\"" + ALOO + "\"}]");

        List<SwapPick> swaps = suggester(KEY).suggestSwaps(adaptation(null));

        JsonNode body = jsonMapper.readTree(seenBody.get());
        assertThat(body.get("tools").get(0).get("name").asString()).isEqualTo("submit_swaps");
        String prompt = body.get("messages").get(0).get("content").asString();
        assertThat(prompt)
                .contains("Jeera rice")
                .contains("Ghee")
                .contains("Rapeseed oil")
                .contains("Tofu");
        assertThat(prompt).doesNotContain("previous answer");
        assertThat(body.get("system").asString()).contains("never invent");
        assertThat(swaps).containsExactly(new SwapPick(JEERA, ALOO));
    }

    @Test
    void aNullReplacementMeansLeaveItOut_andARefusedAnswerIsToldOnTheRetry() throws Exception {
        answer = swapsAnswer("[{\"ingredientId\":\"" + JEERA + "\",\"replacementId\":null}]");

        List<SwapPick> swaps = suggester(KEY).suggestSwaps(adaptation("A replacement is not an available ingredient."));

        assertThat(swaps).containsExactly(new SwapPick(JEERA, null));
        assertThat(seenBody.get())
                .contains("Your previous answer was refused: A replacement is not an available ingredient.");
    }

    @Test
    void swapAnswersThatAreNotChangesAreFailures() {
        answer = "{\"content\":[{\"type\":\"text\",\"text\":\"Use tofu\"}]}";
        assertThatThrownBy(() -> suggester(KEY).suggestSwaps(adaptation(null)))
                .isInstanceOf(PlanSuggestionException.class)
                .hasMessageContaining("did not submit changes");

        answer = swapsAnswer("[{\"ingredientId\":\"nope\",\"replacementId\":null}]");
        assertThatThrownBy(() -> suggester(KEY).suggestSwaps(adaptation(null)))
                .isInstanceOf(PlanSuggestionException.class);
    }
}
