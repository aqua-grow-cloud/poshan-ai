package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.ai.PlanPick;
import com.poshanai.ai.PlanSuggester;
import com.poshanai.ai.PlanSuggestionException;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
@Import(PlanGenerationIT.ScriptedConfig.class)
class PlanGenerationIT extends PlanningIntegrationTest {

    @TestConfiguration
    static class ScriptedConfig {
        @Bean
        @Primary
        ScriptedPlanSuggester scriptedPlanSuggester() {
            return new ScriptedPlanSuggester();
        }
    }

    private static final String GENERATE = PLAN + "/generate";

    @Autowired
    private PlanSuggester planSuggester;

    private ScriptedPlanSuggester ai;

    @BeforeEach
    void publishFiveRecipes() throws Exception {
        ai = (ScriptedPlanSuggester) planSuggester;
        ai.reset();
        importSample();
        for (String key : new String[] {"sambar", "jeera-rice", "palak-paneer", "aloo-chana", "chicken-curry"}) {
            publishAllIngredientsAndRecipe(key);
        }
    }

    private HttpResponse<String> generate(String user, String json) throws Exception {
        return call("POST", GENERATE, user, json);
    }

    private int plannedDays() {
        return (int) (monday.plusDays(7).toEpochDay() - today.toEpochDay());
    }

    @Test
    void theAiPlansTheRestOfTheWeekInTheChosenSlotsAndTheDaysThatAreOverAreLeftAlone(CapturedOutput output)
            throws Exception {
        HttpResponse<String> response = generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode week = json(response);
        int filled = 0;
        for (JsonNode day : week.get("days")) {
            LocalDate date = LocalDate.parse(day.get("date").asText());
            if (date.isBefore(today)) {
                assertThat(day.get("entries").size()).as(date.toString()).isZero();
            } else {
                assertThat(day.get("entries").size()).as(date.toString()).isEqualTo(1);
                assertThat(day.get("entries").get(0).get("slot").asText()).isEqualTo("LUNCH");
                filled++;
            }
        }
        assertThat(filled).isEqualTo(plannedDays());
        assertThat(ai.requests).hasSize(1);
        // The AI was offered the recipes that fit the person, the days still to come and nothing else.
        assertThat(ai.requests.get(0).days()).hasSize(plannedDays()).first().isEqualTo(today);
        assertThat(ai.requests.get(0).slots()).containsExactly("LUNCH");
        assertThat(ai.requests.get(0).candidates()).hasSize(5);
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run WHERE outcome = 'SUCCESS'"))
                .isEqualTo(1);
        assertThat(output.getAll()).doesNotContain("Jeera rice").doesNotContain("Aloo chana");
    }

    @Test
    void onlyTheChosenSlotsAreReplacedAndOtherPlannedMealsStay() throws Exception {
        UUID jeera = recipeId("jeera-rice");
        set("alice", today, "DINNER", jeera);

        generate("alice", "{\"slots\":[\"LUNCH\"]}");

        JsonNode planned = day(week("alice", monday), today);
        assertThat(planned.get("entries").size()).isEqualTo(2);
        assertThat(planned.get("entries").get(1).get("slot").asText()).isEqualTo("DINNER");
        assertThat(planned.get("entries").get(1).get("recipe").get("id").asText())
                .isEqualTo(jeera.toString());
    }

    @Test
    void generatingAgainReplacesWhatWasPlannedBeforeAndAnEarlyRefusalChangesNothing() throws Exception {
        generate("alice", "{\"slots\":[\"LUNCH\"]}");
        String before = jdbcTemplate
                .queryForList(
                        "SELECT recipe_id::text FROM mealplanning.meal_plan_entry ORDER BY plan_date", String.class)
                .toString();
        // The next answer cannot be used (an id nobody offered), so the retry has to be asked for.
        ai.thenAnswer(request -> List.of(new PlanPick(request.days().get(0), "LUNCH", UUID.randomUUID())));
        // The retry puts the recipes in the opposite order.
        ai.thenAnswer(request -> {
            List<PlanPick> forward = ScriptedPlanSuggester.good(request);
            int size = request.candidates().size();
            return forward.stream()
                    .map(pick -> new PlanPick(
                            pick.date(),
                            pick.slot(),
                            request.candidates()
                                    .get(size - 1 - indexOf(request, pick.recipeId()))
                                    .id()))
                    .toList();
        });

        HttpResponse<String> response = generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(ai.requests).hasSize(3);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isEqualTo(plannedDays());
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan")).isEqualTo(1);
        if (plannedDays() > 1) {
            String after = jdbcTemplate
                    .queryForList(
                            "SELECT recipe_id::text FROM mealplanning.meal_plan_entry ORDER BY plan_date", String.class)
                    .toString();
            assertThat(after).isNotEqualTo(before);
        }
    }

    private static int indexOf(com.poshanai.ai.PlanRequest request, UUID recipeId) {
        for (int i = 0; i < request.candidates().size(); i++) {
            if (request.candidates().get(i).id().equals(recipeId)) {
                return i;
            }
        }
        throw new AssertionError("Not offered");
    }

    @Test
    void aRefusedAnswerIsRetriedOnceWithTheProblemStated() throws Exception {
        ai.thenAnswer(request -> List.of(new PlanPick(request.days().get(0), "LUNCH", UUID.randomUUID())));

        HttpResponse<String> response = generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(ai.requests).hasSize(2);
        assertThat(ai.requests.get(0).problemWithLastAnswer()).isNull();
        assertThat(ai.requests.get(1).problemWithLastAnswer()).contains("is not in the list you were given");
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run WHERE outcome = 'SUCCESS'"))
                .isEqualTo(1);
    }

    @Test
    void ifTheRetryFailsTooNothingIsSavedAndTheRunIsRecordedWithACode() throws Exception {
        set("alice", today, "LUNCH", recipeId("jeera-rice"));
        ai.thenAnswer(request -> List.of(new PlanPick(request.days().get(0), "LUNCH", UUID.randomUUID())));
        ai.thenAnswer(request -> List.of());

        HttpResponse<String> response = generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("nothing was saved");
        assertThat(ai.requests).hasSize(2);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT outcome || '/' || rejection_reason FROM mealplanning.generation_run", String.class))
                .isEqualTo("REJECTED/NO_PLAN");
    }

    @Test
    void aProviderFailureIsReportedPlainlyAndNothingIsSaved() throws Exception {
        ai.thenAnswer(request -> {
            throw new PlanSuggestionException("The AI provider answered with an error (529).");
        });

        HttpResponse<String> response = generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("could not plan your week").doesNotContain("529");
        assertThat(ai.requests).hasSize(1);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isZero();
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run WHERE outcome = 'PROVIDER_ERROR'"))
                .isEqualTo(1);
    }

    @Test
    void theAiIsOnlyOfferedRecipesThatFitThePersonsPreferences() throws Exception {
        saveProfile(
                "alice",
                "{\"diet\":\"VEGAN\",\"cuisines\":[],\"excludedIngredientIds\":[\"" + ingredientId("onion") + "\"]}");
        // Vegan and without onion: no sample recipe qualifies, so it is not even asked.
        HttpResponse<String> none = generate("alice", "{\"slots\":[\"LUNCH\"]}");
        saveProfile("alice", "{\"diet\":\"VEGETARIAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");
        ai.reset();

        generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(none.statusCode()).isEqualTo(400);
        assertThat(ai.requests).hasSize(1);
        assertThat(ai.requests.get(0).candidates())
                .extracting(candidate -> candidate.name())
                .containsExactlyInAnyOrder("Sambar", "Jeera rice", "Palak paneer", "Aloo chana");
        assertThat(ai.requests.get(0).candidates())
                .allSatisfy(candidate -> assertThat(candidate.dietTags()).contains("vegetarian"));
    }

    @Test
    void aPickOutsideTheOfferedRecipesIsRefusedEvenIfItIsAPublishedRecipe() throws Exception {
        saveProfile("alice", "{\"diet\":\"VEGETARIAN\",\"cuisines\":[],\"excludedIngredientIds\":[]}");
        UUID chicken = recipeId("chicken-curry");
        ai.thenAnswer(request -> request.days().stream()
                .map(day -> new PlanPick(day, "LUNCH", chicken))
                .toList());
        ai.thenAnswer(request -> request.days().stream()
                .map(day -> new PlanPick(day, "LUNCH", chicken))
                .toList());

        HttpResponse<String> response = generate("alice", "{\"slots\":[\"LUNCH\"]}");

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan_entry")).isZero();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT rejection_reason FROM mealplanning.generation_run", String.class))
                .isEqualTo("UNKNOWN_RECIPE");
    }

    @Test
    void tooFewMatchingRecipesIsSaidWithoutAskingTheAi() throws Exception {
        // Seven days of lunch and dinner need at least seven recipes at two uses each; only five exist.
        HttpResponse<String> response = generate("alice", "{\"week\":\"" + monday.plusWeeks(1) + "\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Not enough recipes fit your food preferences");
        assertThat(ai.requests).isEmpty();
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run")).isZero();
    }

    @Test
    void thereAreFivePlansPerPersonPerDayAndTheStatusSaysHowManyAreLeft() throws Exception {
        assertThat(json(get(PLAN + "/ai", "alice")).get("remainingToday").asInt())
                .isEqualTo(5);
        for (int i = 0; i < 5; i++) {
            assertThat(generate("alice", "{\"week\":\"" + monday.plusWeeks(1) + "\",\"slots\":[\"LUNCH\"]}")
                            .statusCode())
                    .isEqualTo(200);
        }

        HttpResponse<String> sixth =
                generate("alice", "{\"week\":\"" + monday.plusWeeks(1) + "\",\"slots\":[\"LUNCH\"]}");

        assertThat(sixth.statusCode()).isEqualTo(429);
        assertThat(sixth.body()).contains("all of today's AI plans");
        assertThat(ai.requests).hasSize(5);
        assertThat(json(get(PLAN + "/ai", "alice")).get("remainingToday").asInt())
                .isZero();
        // The allowance is personal: someone else is not affected.
        assertThat(json(get(PLAN + "/ai", "bob")).get("remainingToday").asInt()).isEqualTo(5);
        assertThat(generate("bob", "{\"week\":\"" + monday.plusWeeks(1) + "\",\"slots\":[\"LUNCH\"]}")
                        .statusCode())
                .isEqualTo(200);
    }

    @Test
    void failedAttemptsCountTowardsTheDailyAllowanceBecauseTheyCostMoney() throws Exception {
        for (int i = 0; i < 5; i++) {
            ai.thenAnswer(request -> {
                throw new PlanSuggestionException("down");
            });
            assertThat(generate("alice", "{\"slots\":[\"LUNCH\"]}").statusCode())
                    .isEqualTo(502);
        }

        assertThat(generate("alice", "{\"slots\":[\"LUNCH\"]}").statusCode()).isEqualTo(429);
    }

    @Test
    void theGeneratedPlanIsPrivateAndTheAuditSaysWhatWasPlannedButNeverWhich() throws Exception {
        generate("alice", "{\"slots\":[\"LUNCH\"]}");

        for (String other : new String[] {"carol", "bob"}) {
            for (JsonNode day : week(other, monday).get("days")) {
                assertThat(day.get("entries").size()).as(other).isZero();
            }
        }
        assertThat(count("SELECT count(*) FROM mealplanning.meal_plan WHERE family_group_id = ?", familyA))
                .isEqualTo(1);
        String metadata = jdbcTemplate.queryForObject(
                "SELECT metadata::text FROM audit.audit_event WHERE action = 'PLAN_GENERATED' AND family_group_id = ?",
                String.class,
                familyA);
        assertThat(metadata)
                .contains("LUNCH")
                .contains("scripted")
                .doesNotContain("Jeera")
                .doesNotContain("Sambar");
        assertThat(count(
                        "SELECT count(*) FROM audit.audit_event WHERE action = 'PLAN_GENERATED' AND family_group_id = ?",
                        familyA))
                .isEqualTo(1);
    }

    @Test
    void whenTheAiIsOffNothingIsAskedAndTheStatusSaysSo() throws Exception {
        ai.available = false;

        HttpResponse<String> response = generate("alice", "{}");

        assertThat(json(get(PLAN + "/ai", "alice")).get("available").asBoolean())
                .isFalse();
        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("switched off");
        assertThat(ai.requests).isEmpty();
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run")).isZero();
    }

    @Test
    void weeksThatAreOverCannotBePlannedAndPeopleWithoutAFamilyOrTokenGetNothing() throws Exception {
        assertThat(generate("alice", "{\"week\":\"" + monday.minusWeeks(1) + "\"}")
                        .statusCode())
                .isEqualTo(400);
        for (String user : new String[] {"dave", "operator"}) {
            assertThat(generate(user, "{}").statusCode()).as(user).isEqualTo(404);
            assertThat(get(PLAN + "/ai", user).statusCode()).as(user).isEqualTo(404);
        }
        assertThat(get(PLAN + "/ai").statusCode()).isEqualTo(401);
        assertThat(ai.requests).isEmpty();
    }
}
