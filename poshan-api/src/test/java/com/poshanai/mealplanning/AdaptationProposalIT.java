package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.ai.PlanSuggester;
import com.poshanai.ai.PlanSuggestionException;
import com.poshanai.ai.SwapPick;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

@ExtendWith(OutputCaptureExtension.class)
@Import(PlanGenerationIT.ScriptedConfig.class)
class AdaptationProposalIT extends PlanningIntegrationTest {

    private static final String ADAPTATIONS = "/api/v1/me/adaptations";

    @Autowired
    private PlanSuggester planSuggester;

    private ScriptedPlanSuggester ai;
    private UUID jeera;
    private UUID ghee;
    private UUID oil;
    private UUID tofu;

    @BeforeEach
    void setUp() throws Exception {
        ai = (ScriptedPlanSuggester) planSuggester;
        ai.reset();
        importSample();
        for (String key : new String[] {"jeera-rice", "aloo-chana", "palak-paneer"}) {
            publishAllIngredientsAndRecipe(key);
        }
        ObjectNode extra = jsonMapper.createObjectNode();
        extra.put("formatVersion", 1);
        extra.putArray("sources").addObject().put("name", "TEST-ONLY").put("version", "0");
        ObjectNode tofuEntry = extra.putArray("ingredients").addObject();
        tofuEntry
                .put("key", "tofu")
                .put("name", "Tofu")
                .put("purchaseChannel", "SUPERMARKET")
                .put("groceryCategory", "protein")
                .put("dietClass", "VEGAN");
        tofuEntry.putArray("allergens");
        tofuEntry
                .putObject("composition")
                .put("sourceName", "TEST-ONLY")
                .put("sourceVersion", "0")
                .put("sourceRecordRef", "tofu")
                .put("proteinG", 12)
                .put("carbsG", 3)
                .put("fatG", 6)
                .put("fibreG", 1);
        assertThat(importAsOperator(extra).statusCode()).isEqualTo(200);
        tofu = ingredientId("tofu");
        setStatus("ingredients", tofu, "REVIEWED");
        setStatus("ingredients", tofu, "PUBLISHED");
        jeera = recipeId("jeera-rice");
        ghee = ingredientId("ghee");
        oil = ingredientId("rapeseed-oil");
        saveProfile("alice", "{\"diet\":\"ANY\",\"cuisines\":[],\"excludedIngredientIds\":[\"" + ghee + "\"]}");
    }

    private HttpResponse<String> propose(String user, UUID recipe) throws Exception {
        return call("POST", ADAPTATIONS + "/propose", user, "{\"recipeId\":\"" + recipe + "\"}");
    }

    private int runs(String outcome) {
        return count(
                "SELECT count(*) FROM mealplanning.generation_run WHERE kind = 'ADAPTATION' AND outcome = ?", outcome);
    }

    @Test
    void theAiProposesChangesAndTheResponseShowsThemWithNutritionBeforeAndAfterWithoutSavingAnything(
            CapturedOutput output) throws Exception {
        HttpResponse<String> response = propose("alice", jeera);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode preview = json(response);
        assertThat(preview.get("recipeName").asText()).isEqualTo("Jeera rice");
        assertThat(preview.get("changes").size()).isEqualTo(1);
        assertThat(preview.get("changes").get(0).get("ingredientName").asText()).isEqualTo("Ghee");
        assertThat(preview.get("changes").get(0).get("replacementName").isNull())
                .isFalse();
        // Both numbers are computed by the engine, and they differ because the ingredient changed.
        double before = preview.get("before").get("perServing").get("proteinG").asDouble();
        double after = preview.get("after").get("perServing").get("proteinG").asDouble();
        assertThat(before).isNotEqualTo(after);
        assertThat(count("SELECT count(*) FROM catalogue.recipe WHERE origin = 'AI_ADAPTED'"))
                .isZero();
        assertThat(runs("SUCCESS")).isEqualTo(1);
        assertThat(
                        count(
                                "SELECT count(*) FROM mealplanning.generation_run WHERE kind = 'ADAPTATION' AND week_start IS NULL"))
                .isEqualTo(1);
        assertThat(output.getAll()).doesNotContain("Ghee").doesNotContain("Jeera rice");
    }

    @Test
    void theAiIsOnlyToldAboutThisRecipeItsConflictingIngredientAndTheAllowedReplacements() throws Exception {
        propose("alice", jeera);

        assertThat(ai.swapRequests).hasSize(1);
        var request = ai.swapRequests.get(0);
        assertThat(request.recipeName()).isEqualTo("Jeera rice");
        assertThat(request.conflicting()).extracting(line -> line.name()).containsExactly("Ghee");
        assertThat(request.conflicting().get(0).grams()).isEqualByComparingTo("15");
        // The avoided ingredient is never offered, so the AI is not told what the person avoids beyond this recipe.
        assertThat(request.allowedReplacements())
                .extracting(option -> option.name())
                .contains("Rapeseed oil", "Tofu")
                .doesNotContain("Ghee");
        assertThat(request.toString())
                .doesNotContain("alice")
                .doesNotContain("Family")
                .doesNotContain("poshan.test");
    }

    @Test
    void forAVeganTheOnlyReplacementsOfferedAreVegan() throws Exception {
        saveProfile("alice", "{\"diet\":\"VEGAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");

        propose("alice", jeera);

        assertThat(ai.swapRequests.get(0).allowedReplacements())
                .extracting(option -> option.name())
                .contains("Tofu", "Rapeseed oil")
                .doesNotContain("Ghee", "Paneer");
    }

    @Test
    void aRefusedAnswerIsRetriedOnceWithTheProblemStatedAndTheSecondAnswerIsUsed() throws Exception {
        // First the AI "replaces" ghee with ghee, which the person avoids; the retry gets the default good answer.
        ai.thenSwaps(
                request -> List.of(new SwapPick(request.conflicting().get(0).ingredientId(), ghee)));

        HttpResponse<String> response = propose("alice", jeera);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(ai.swapRequests).hasSize(2);
        assertThat(ai.swapRequests.get(1).problemWithLastAnswer()).isNotNull();
        assertThat(runs("SUCCESS")).isEqualTo(1);
        assertThat(runs("REJECTED")).isZero();
    }

    @Test
    void ifTheAnswerIsRefusedTwiceNothingIsProposedAndTheRunIsRecordedWithACode() throws Exception {
        ai.thenSwaps(
                request -> List.of(new SwapPick(request.conflicting().get(0).ingredientId(), ghee)));
        ai.thenSwaps(request -> List.of());

        HttpResponse<String> response = propose("alice", jeera);

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("nothing was proposed");
        assertThat(ai.swapRequests).hasSize(2);
        assertThat(ai.swapRequests.get(0).problemWithLastAnswer()).isNull();
        assertThat(ai.swapRequests.get(1).problemWithLastAnswer()).contains("does not fit your food preferences");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT rejection_reason FROM mealplanning.generation_run WHERE kind = 'ADAPTATION'",
                        String.class))
                .isEqualTo("INVALID_SWAPS");
        assertThat(runs("REJECTED")).isEqualTo(1);
    }

    @Test
    void aProviderFailureIsReportedPlainly() throws Exception {
        ai.thenSwaps(request -> {
            throw new PlanSuggestionException("The AI provider answered with an error (529).");
        });

        HttpResponse<String> response = propose("alice", jeera);

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("could not adapt this recipe").doesNotContain("529");
        assertThat(runs("PROVIDER_ERROR")).isEqualTo(1);
    }

    @Test
    void whatTheAiProposesCanBeSavedAndTheSavedRecipeMatchesThePreview() throws Exception {
        JsonNode preview = json(propose("alice", jeera));
        List<String> swaps = new java.util.ArrayList<>();
        preview.get("changes")
                .forEach(change -> swaps.add("{\"ingredientId\":\""
                        + change.get("ingredientId").asText() + "\",\"replacementIngredientId\":"
                        + (change.get("replacementIngredientId").isNull()
                                ? "null"
                                : "\"" + change.get("replacementIngredientId").asText() + "\"")
                        + "}"));

        HttpResponse<String> saved = call(
                "POST",
                ADAPTATIONS,
                "alice",
                "{\"recipeId\":\"" + jeera + "\",\"swaps\":[" + String.join(",", swaps) + "]}");

        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(201);
        assertThat(json(saved).get("kcalPerServing").asDouble())
                .isCloseTo(
                        preview.get("after").get("perServing").get("kcal").asDouble(),
                        org.assertj.core.data.Offset.offset(0.05));
        // After saving, the recipe is no longer one to adapt.
        assertThat(propose("alice", jeera).statusCode()).isEqualTo(409);
    }

    @Test
    void proposalsAndPlansShareTheDailyAllowanceAndAFailedOneCountsToo() throws Exception {
        // Enough recipes without ghee to plan a week of lunches.
        publishAllIngredientsAndRecipe("sambar");
        publishAllIngredientsAndRecipe("chicken-curry");
        for (int i = 0; i < 3; i++) {
            HttpResponse<String> plan = call(
                    "POST",
                    PLAN + "/generate",
                    "alice",
                    "{\"week\":\"" + monday.plusWeeks(1) + "\",\"slots\":[\"LUNCH\"]}");
            assertThat(plan.statusCode()).as("plan " + i + ": " + plan.body()).isEqualTo(200);
        }
        assertThat(json(get(PLAN + "/ai", "alice")).get("remainingToday").asInt())
                .isEqualTo(2);
        assertThat(propose("alice", jeera).statusCode()).isEqualTo(200);
        ai.thenSwaps(request -> {
            throw new PlanSuggestionException("down");
        });
        assertThat(propose("alice", jeera).statusCode()).isEqualTo(502);

        HttpResponse<String> sixth = propose("alice", jeera);

        assertThat(sixth.statusCode()).isEqualTo(429);
        assertThat(sixth.body()).contains("all of today's AI plans");
        assertThat(json(get(PLAN + "/ai", "alice")).get("remainingToday").asInt())
                .isZero();
        assertThat(call("POST", PLAN + "/generate", "alice", "{\"slots\":[\"LUNCH\"]}")
                        .statusCode())
                .isEqualTo(429);
        assertThat(ai.swapRequests).hasSize(2);
    }

    @Test
    void nothingIsAskedOfTheAiWhenTheRecipeCannotBeAdaptedOrTheAiIsOff() throws Exception {
        // A recipe that already fits, one that does not exist, one the person has no right to, and no family.
        assertThat(propose("alice", recipeId("aloo-chana")).statusCode()).isEqualTo(400);
        assertThat(propose("alice", UUID.randomUUID()).statusCode()).isEqualTo(404);
        assertThat(propose("alice", recipeId("sambar")).statusCode())
                .as("a draft recipe")
                .isEqualTo(404);
        assertThat(propose("dave", jeera).statusCode()).isEqualTo(404);
        assertThat(call("POST", ADAPTATIONS + "/propose", "alice", "{}").statusCode())
                .isEqualTo(400);
        saveProfile(
                "alice",
                "{\"diet\":\"ANY\",\"maxCookingMinutes\":20,\"cuisines\":[],\"excludedIngredientIds\":[\"" + ghee
                        + "\"]}");
        assertThat(propose("alice", jeera).statusCode()).as("cooking time").isEqualTo(400);
        saveProfile("alice", "{\"diet\":\"ANY\",\"cuisines\":[],\"excludedIngredientIds\":[\"" + ghee + "\"]}");
        ai.available = false;
        HttpResponse<String> off = propose("alice", jeera);

        assertThat(off.statusCode()).isEqualTo(502);
        assertThat(off.body()).contains("switched off");
        assertThat(call("POST", ADAPTATIONS + "/propose", "alice", "{\"recipeId\":\"" + jeera + "\"}")
                        .statusCode())
                .isEqualTo(502);
        assertThat(ai.swapRequests).isEmpty();
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run")).isZero();
    }

    @Test
    void withoutATokenThereIsNothing() throws Exception {
        assertThat(http.send(
                                java.net.http.HttpRequest.newBuilder(api(ADAPTATIONS + "/propose"))
                                        .header("Content-Type", "application/json")
                                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                                                "{\"recipeId\":\"" + jeera + "\"}"))
                                        .build(),
                                HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isIn(401, 403);
        assertThat(ai.swapRequests).isEmpty();
    }
}
