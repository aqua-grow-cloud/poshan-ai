package com.poshanai.ai;

import com.poshanai.platform.PoshanProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
 * Asks a language model running in the cluster (Ollama) to choose recipes. One request to {@code /api/chat}, with a
 * JSON schema in {@code format} so the reply can only be the shape and the values we allow. A small model copes
 * badly with long ids, so recipes and ingredients are sent under short labels (R1, I2, O3) and mapped back here.
 * Nothing leaves the cluster. Like the Claude adapter it sends recipe names, cuisines, times and diet tags, never
 * anything about a person, and it logs neither the prompt nor the answer. The answer is still only a suggestion: the
 * caller validates it.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "poshan.ai", name = "provider", havingValue = "ollama")
class OllamaPlanSuggester implements PlanSuggester {

    /** Recipes sent at most, so the prompt fits the context window (Ollama cuts an over-long prompt silently). */
    static final int MAX_CANDIDATES = 80;

    private static final int CONTEXT_TOKENS = 8192;
    private static final String KEEP_ALIVE = "30m";
    private static final Duration AVAILABILITY_CACHE = Duration.ofSeconds(30);

    private final PoshanProperties.Ai settings;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;

    private volatile long checkedAtNanos;
    private volatile boolean modelInstalled;
    private volatile boolean checked;

    OllamaPlanSuggester(PoshanProperties poshanProperties, JsonMapper jsonMapper) {
        this.settings = poshanProperties.ai();
        this.jsonMapper = jsonMapper;
        HttpClient httpClient =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(settings.timeoutSeconds()));
        this.restClient = RestClient.builder()
                .baseUrl(settings.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    /** True when the server answers and the model has been downloaded; looked up at most every 30 seconds. */
    @Override
    public boolean available() {
        long now = System.nanoTime();
        if (checked && now - checkedAtNanos < AVAILABILITY_CACHE.toNanos()) {
            return modelInstalled;
        }
        boolean installed = false;
        try {
            String body = restClient.get().uri("/api/tags").retrieve().body(String.class);
            for (JsonNode model : jsonMapper.readTree(body).path("models")) {
                String name = model.path("name").asString("");
                if (name.equals(settings.model()) || name.equals(settings.model() + ":latest")) {
                    installed = true;
                }
            }
        } catch (RuntimeException e) {
            log.warn(
                    "The AI server could not be asked which models it has: {}",
                    e.getClass().getSimpleName());
        }
        modelInstalled = installed;
        checkedAtNanos = now;
        checked = true;
        return installed;
    }

    @Override
    public String provider() {
        return "ollama";
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public List<PlanPick> suggest(PlanRequest request) {
        List<PlanCandidate> candidates =
                request.candidates().stream().limit(MAX_CANDIDATES).toList();
        List<String> labels = labels("R", candidates.size());
        // One required key for every day and slot, each holding a recipe label: the model cannot repeat a slot or
        // leave one out, which a free-form list let a small model do.
        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, PlanPick> slots = new LinkedHashMap<>();
        for (LocalDate day : request.days()) {
            for (String slot : request.slots()) {
                String key = day + " " + slot;
                properties.put(key, Map.of("enum", labels));
                slots.put(key, new PlanPick(day, slot, null));
            }
        }
        Map<String, Object> format =
                Map.of("type", "object", "properties", properties, "required", List.copyOf(properties.keySet()));
        JsonNode answer = chat(planSystemPrompt(), planUserPrompt(request, candidates, labels, slots.keySet()), format);

        List<PlanPick> picks = new ArrayList<>();
        for (Map.Entry<String, PlanPick> slot : slots.entrySet()) {
            int index = labels.indexOf(answer.path(slot.getKey()).asString(""));
            if (index < 0) {
                throw new PlanSuggestionException("The AI answered with a pick that is not one of the recipes.");
            }
            picks.add(new PlanPick(
                    slot.getValue().date(),
                    slot.getValue().slot(),
                    candidates.get(index).id()));
        }
        return picks;
    }

    @Override
    public List<SwapPick> suggestSwaps(AdaptationRequest request) {
        List<AdaptationRequest.Line> lines = request.conflicting();
        List<AdaptationRequest.Option> options = request.allowedReplacements();
        List<String> lineLabels = labels("I", lines.size());
        List<String> optionLabels = labels("O", options.size());

        List<String> replacementValues = new ArrayList<>(optionLabels);
        replacementValues.add(null);
        Map<String, Object> swap = new LinkedHashMap<>();
        swap.put("ingredient", Map.of("enum", lineLabels));
        swap.put("replacement", Map.of("enum", replacementValues));
        JsonNode answer = chat(
                swapsSystemPrompt(),
                swapsUserPrompt(request, lineLabels, optionLabels),
                schema("swaps", pickItem(swap)));

        Map<String, UUID> lineIds = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            lineIds.put(lineLabels.get(i), lines.get(i).ingredientId());
        }
        Map<String, UUID> optionIds = new HashMap<>();
        for (int i = 0; i < options.size(); i++) {
            optionIds.put(optionLabels.get(i), options.get(i).ingredientId());
        }
        List<SwapPick> swaps = new ArrayList<>();
        for (JsonNode item : answer.path("swaps")) {
            UUID ingredient = lineIds.get(item.path("ingredient").asString(""));
            JsonNode replacement = item.path("replacement");
            UUID replacementId = replacement.isNull() || replacement.isMissingNode()
                    ? null
                    : optionIds.get(replacement.asString(""));
            boolean unknownReplacement = replacementId == null && !replacement.isNull() && !replacement.isMissingNode();
            if (ingredient == null || unknownReplacement) {
                throw new PlanSuggestionException("The AI answered with a change that is not an ingredient.");
            }
            swaps.add(new SwapPick(ingredient, replacementId));
        }
        return swaps;
    }

    private static List<String> labels(String prefix, int count) {
        List<String> labels = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            labels.add(prefix + i);
        }
        return labels;
    }

    private static Map<String, Object> pickItem(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties, "required", List.copyOf(properties.keySet()));
    }

    private static Map<String, Object> schema(String listName, Map<String, Object> item) {
        return Map.of(
                "type", "object",
                "properties", Map.of(listName, Map.of("type", "array", "items", item)),
                "required", List.of(listName));
    }

    /** One chat request; the model's reply is JSON by construction, parsed here. */
    private JsonNode chat(String system, String user, Map<String, Object> format) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("stream", false);
        body.put("think", false);
        body.put("keep_alive", KEEP_ALIVE);
        body.put("options", Map.of("temperature", 0, "num_ctx", CONTEXT_TOKENS));
        body.put(
                "messages",
                List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", user)));
        body.put("format", format);
        try {
            String reply = restClient
                    .post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            String content =
                    jsonMapper.readTree(reply).path("message").path("content").asString("");
            return jsonMapper.readTree(content);
        } catch (RestClientResponseException e) {
            log.warn(
                    "The AI server refused a request with status {}: {}",
                    e.getStatusCode().value(),
                    reasonIn(e.getResponseBodyAsString()));
            throw new PlanSuggestionException(
                    "The AI server answered with an error (" + e.getStatusCode().value() + ").");
        } catch (RestClientException e) {
            log.warn("The AI server could not be reached: {}", e.getClass().getSimpleName());
            throw new PlanSuggestionException("The AI server could not be reached.", e);
        } catch (RuntimeException e) {
            throw new PlanSuggestionException("The AI server's answer could not be read.", e);
        }
    }

    private String reasonIn(String body) {
        try {
            String reason = jsonMapper.readTree(body).path("error").asString("no reason given");
            return reason.length() > 300 ? reason.substring(0, 300) + "…" : reason;
        } catch (RuntimeException e) {
            return "no reason given";
        }
    }

    private static String planSystemPrompt() {
        return "You plan meals. You choose recipes only from the list you are given, by their label such as R1. "
                + "You answer only with JSON. You never invent a recipe.";
    }

    private static String planUserPrompt(
            PlanRequest request,
            List<PlanCandidate> candidates,
            List<String> labels,
            java.util.Collection<String> keys) {
        StringBuilder text = new StringBuilder();
        text.append(
                "Choose exactly one recipe for every combination of day and slot below, using only these recipes.\n");
        text.append("Use no recipe more than ")
                .append(request.maxRepeats())
                .append(" times. Prefer variety of cuisines.\n\n");
        text.append("Answer with a JSON object that has exactly these keys, each holding one recipe label:\n");
        keys.forEach(key -> text.append("- ").append(key).append('\n'));
        text.append('\n');
        text.append("Recipes (label | name | cuisine | minutes | diet tags):\n");
        for (int i = 0; i < candidates.size(); i++) {
            PlanCandidate candidate = candidates.get(i);
            text.append(labels.get(i))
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
        appendProblem(text, request.problemWithLastAnswer());
        return text.toString();
    }

    private static String swapsSystemPrompt() {
        return "You adapt one recipe. For each ingredient you are told to change, you choose a replacement only from "
                + "the list you are given, by its label such as O1, or you leave the ingredient out with null. "
                + "You answer only with JSON. You never invent an ingredient.";
    }

    private static String swapsUserPrompt(
            AdaptationRequest request, List<String> lineLabels, List<String> optionLabels) {
        StringBuilder text = new StringBuilder();
        text.append("Recipe: ").append(request.recipeName()).append("\n\n");
        text.append("Ingredients to change (label | name | grams). Give each one a replacement, or null when "
                + "nothing in the list suits the recipe:\n");
        for (int i = 0; i < request.conflicting().size(); i++) {
            AdaptationRequest.Line line = request.conflicting().get(i);
            text.append(lineLabels.get(i))
                    .append(" | ")
                    .append(line.name())
                    .append(" | ")
                    .append(line.grams())
                    .append('\n');
        }
        text.append("\nAllowed replacements (label | name):\n");
        for (int i = 0; i < request.allowedReplacements().size(); i++) {
            text.append(optionLabels.get(i))
                    .append(" | ")
                    .append(request.allowedReplacements().get(i).name())
                    .append('\n');
        }
        appendProblem(text, request.problemWithLastAnswer());
        return text.toString();
    }

    private static void appendProblem(StringBuilder text, String problem) {
        if (problem != null) {
            text.append("\nYour previous answer was refused: ").append(problem).append('\n');
        }
    }
}
