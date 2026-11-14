package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.ai.PlanSuggester;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The application as deployed by default: no AI provider configured, so the AI is off and plans are made by hand. */
class PlanGenerationDisabledIT extends PlanningIntegrationTest {

    @Autowired
    private PlanSuggester planSuggester;

    @Test
    void withoutAProviderTheAiIsOffAndNothingIsRecorded() throws Exception {
        HttpResponse<String> status = get(PLAN + "/ai", "alice");
        HttpResponse<String> generate = call("POST", PLAN + "/generate", "alice", "{}");

        assertThat(planSuggester.provider()).isEqualTo("disabled");
        assertThat(status.statusCode()).isEqualTo(200);
        assertThat(json(status).get("available").asBoolean()).isFalse();
        assertThat(generate.statusCode()).isEqualTo(502);
        assertThat(generate.body()).contains("AI planning is switched off");
        assertThat(count("SELECT count(*) FROM mealplanning.generation_run")).isZero();
    }

    @Test
    void thePlanCanStillBeBuiltByHandWhileTheAiIsOff() throws Exception {
        importSample();
        publishAllIngredientsAndRecipe("jeera-rice");

        assertThat(set("alice", today, "LUNCH", recipeId("jeera-rice")).statusCode())
                .isEqualTo(200);
    }
}
