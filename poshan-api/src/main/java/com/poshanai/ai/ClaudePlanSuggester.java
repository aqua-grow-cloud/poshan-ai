package com.poshanai.ai;

import com.poshanai.platform.PoshanProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks Claude to choose recipes by calling the Messages API directly: one request, one tool ({@code submit_plan}),
 * and the answer is the tool call's input. The only class that knows the provider's request and response shapes
 * (taken from Anthropic's documentation, not yet exercised against the live service). It sends recipe names,
 * cuisines, times and diet tags and the days and slots to fill, never anything about a person, and it logs neither
 * the prompt nor the answer nor the key.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "poshan.ai", name = "provider", havingValue = "claude")
class ClaudePlanSuggester implements PlanSuggester {

    private static final String TOOL = "submit_plan";
    private static final String SWAPS_TOOL = "submit_swaps";
    private static final int MAX_TOKENS = 4096;

    private final PoshanProperties.Ai settings;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    ClaudePlanSuggester(PoshanProperties poshanProperties, JsonMapper jsonMapper) {
        this.settings = poshanProperties.ai();
        this.jsonMapper = jsonMapper;
        Duration timeout = Duration.ofSeconds(settings.timeoutSeconds());
        HttpClient httpClient =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(settings.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public boolean available() {
        return settings.apiKey() != null && !settings.apiKey().isBlank();
    }

    @Override
    public String provider() {
        return "claude";
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public List<PlanPick> suggest(PlanRequest request) {
        requireKey();
        JsonNode response = send(requestBody(systemPrompt(), userPrompt(request), planTool(request)));
        return picksFrom(response);
    }

    @Override
    public List<SwapPick> suggestSwaps(AdaptationRequest request) {
        requireKey();
        JsonNode response = send(requestBody(swapsSystemPrompt(), swapsUserPrompt(request), swapsTool()));
        return swapsFrom(response);
    }

    private void requireKey() {
        if (!available()) {
            throw new PlanSuggestionException("AI planning has no key configured.");
        }
    }

    private JsonNode send(Map<String, Object> body) {
        try {
            String answer = restClient
                    .post()
                    .uri("/v1/messages")
                    .header("x-api-key", settings.apiKey())
                    .header("anthropic-version", settings.apiVersion())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return jsonMapper.readTree(answer);
        } catch (RestClientResponseException e) {
            // Why the provider refused (its error type and a short message, for example a low credit balance), so a
            // failure can be understood from the log. The key is blanked out if it ever appears.
            log.warn(
                    "The AI provider refused a request with status {}: {}",
                    e.getStatusCode().value(),
                    reasonIn(e.getResponseBodyAsString()));
            throw new PlanSuggestionException("The AI provider answered with an error ("
                    + e.getStatusCode().value() + ").");
        } catch (RestClientException e) {
            log.warn("The AI provider could not be reached: {}", e.getClass().getSimpleName());
            throw new PlanSuggestionException("The AI provider could not be reached.", e);
        } catch (RuntimeException e) {
            throw new PlanSuggestionException("The AI provider's answer could not be read.", e);
        }
    }

    /** The provider's error type and message from an error body, short and without the key; or "no reason given". */
    private String reasonIn(String body) {
        try {
            JsonNode error = jsonMapper.readTree(body).path("error");
            String reason = error.path("type").asString("") + " | "
                    + error.path("message").asString("");
            reason = reason.replace(settings.apiKey(), "[key]");
            return reason.length() > 300 ? reason.substring(0, 300) + "…" : reason;
        } catch (RuntimeException e) {
            return "no reason given";
        }
    }

    private Map<String, Object> requestBody(String system, String user, Map<String, Object> tool) {
        return Map.of(
                "model", settings.model(),
                "max_tokens", MAX_TOKENS,
                "system", system,
                "messages", List.of(Map.of("role", "user", "content", user)),
                "tools", List.of(tool));
    }

    private static String swapsSystemPrompt() {
        return "You adapt one recipe. For each ingredient you are told to change, you choose a replacement only from "
                + "the list you are given, by its id, or you leave the ingredient out. You answer only by calling the "
                + SWAPS_TOOL + " tool. You never invent an ingredient or an id.";
    }

    private static String swapsUserPrompt(AdaptationRequest request) {
        StringBuilder text = new StringBuilder();
        text.append("Recipe: ").append(request.recipeName()).append("\n\n");
        text.append("Ingredients to change (id | name | grams). Give each one a replacement, or leave it out when "
                + "nothing in the list suits the recipe:\n");
        for (AdaptationRequest.Line line : request.conflicting()) {
            text.append(line.ingredientId())
                    .append(" | ")
                    .append(line.name())
                    .append(" | ")
                    .append(line.grams())
                    .append('\n');
        }
        text.append("\nAllowed replacements (id | name):\n");
        for (AdaptationRequest.Option option : request.allowedReplacements()) {
            text.append(option.ingredientId())
                    .append(" | ")
                    .append(option.name())
                    .append('\n');
        }
        if (request.problemWithLastAnswer() != null) {
            text.append("\nYour previous answer was refused: ")
                    .append(request.problemWithLastAnswer())
                    .append('\n');
        }
        return text.toString();
    }

    private static Map<String, Object> swapsTool() {
        Map<String, Object> swap = Map.of(
                "type", "object",
                "properties",
                        Map.of(
                                "ingredientId",
                                        Map.of("type", "string", "description", "The id of the ingredient to change."),
                                "replacementId",
                                        Map.of(
                                                "type",
                                                List.of("string", "null"),
                                                "description",
                                                "The id of the replacement, or null to leave the ingredient out.")),
                "required", List.of("ingredientId", "replacementId"));
        return Map.of(
                "name",
                SWAPS_TOOL,
                "description",
                "Submit the changes: one replacement, or none, for each ingredient to change.",
                "input_schema",
                Map.of(
                        "type", "object",
                        "properties", Map.of("swaps", Map.of("type", "array", "items", swap)),
                        "required", List.of("swaps")));
    }

    private List<SwapPick> swapsFrom(JsonNode response) {
        for (JsonNode block : response.path("content")) {
            if ("tool_use".equals(block.path("type").asString())
                    && SWAPS_TOOL.equals(block.path("name").asString())) {
                List<SwapPick> swaps = new ArrayList<>();
                for (JsonNode swap : block.path("input").path("swaps")) {
                    try {
                        JsonNode replacement = swap.path("replacementId");
                        swaps.add(new SwapPick(
                                UUID.fromString(swap.path("ingredientId").asString()),
                                replacement.isNull() || replacement.isMissingNode()
                                        ? null
                                        : UUID.fromString(replacement.asString())));
                    } catch (RuntimeException e) {
                        throw new PlanSuggestionException("The AI answered with a change that is not an ingredient.");
                    }
                }
                return swaps;
            }
        }
        throw new PlanSuggestionException("The AI did not submit changes.");
    }

    private static String systemPrompt() {
        return "You plan meals. You choose recipes only from the list you are given, by their id, and you answer only "
                + "by calling the " + TOOL + " tool. You never invent a recipe or an id.";
    }

    private static String userPrompt(PlanRequest request) {
        StringBuilder text = new StringBuilder();
        text.append(
                "Choose exactly one recipe for every combination of day and slot below, using only these recipes.\n");
        text.append("Use no recipe more than ")
                .append(request.maxRepeats())
                .append(" times. Prefer variety of cuisines.\n\n");
        text.append("Days: ")
                .append(request.days())
                .append("\nSlots: ")
                .append(String.join(", ", request.slots()))
                .append("\n\n");
        text.append("Recipes (id | name | cuisine | minutes | diet tags):\n");
        for (PlanCandidate candidate : request.candidates()) {
            text.append(candidate.id())
                    .append(" | ")
                    .append(candidate.name())
                    .append(" | ")
                    .append(candidate.cuisine())
                    .append(" | ")
                    .append(candidate.totalMinutes())
                    .append(" | ")
                    .append(String.join(", ", candidate.dietTags()))
                    .append('\n');
        }
        if (request.problemWithLastAnswer() != null) {
            text.append("\nYour previous answer was refused: ")
                    .append(request.problemWithLastAnswer())
                    .append('\n');
        }
        return text.toString();
    }

    private static Map<String, Object> planTool(PlanRequest request) {
        Map<String, Object> pick = Map.of(
                "type", "object",
                "properties",
                        Map.of(
                                "date", Map.of("type", "string", "description", "The day, as YYYY-MM-DD."),
                                "slot", Map.of("type", "string", "enum", request.slots()),
                                "recipeId", Map.of("type", "string", "description", "The id of the chosen recipe.")),
                "required", List.of("date", "slot", "recipeId"));
        return Map.of(
                "name",
                TOOL,
                "description",
                "Submit the plan: one recipe id for each day and slot.",
                "input_schema",
                Map.of(
                        "type", "object",
                        "properties", Map.of("picks", Map.of("type", "array", "items", pick)),
                        "required", List.of("picks")));
    }

    private List<PlanPick> picksFrom(JsonNode response) {
        for (JsonNode block : response.path("content")) {
            if ("tool_use".equals(block.path("type").asString())
                    && TOOL.equals(block.path("name").asString())) {
                List<PlanPick> picks = new ArrayList<>();
                for (JsonNode pick : block.path("input").path("picks")) {
                    try {
                        picks.add(new PlanPick(
                                LocalDate.parse(pick.path("date").asString()),
                                pick.path("slot").asString(),
                                UUID.fromString(pick.path("recipeId").asString())));
                    } catch (RuntimeException e) {
                        throw new PlanSuggestionException(
                                "The AI answered with a pick that is not a recipe, day and slot.");
                    }
                }
                return picks;
            }
        }
        throw new PlanSuggestionException("The AI did not submit a plan.");
    }
}
