package com.poshanai.mealplanning;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.ai.PlanPick;
import com.poshanai.mealplanning.internal.PlanValidator;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlanValidatorTest {

    private static final LocalDate MON = LocalDate.parse("2026-11-16");
    private static final LocalDate TUE = MON.plusDays(1);
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID NOT_OFFERED = UUID.randomUUID();

    private final PlanValidator planValidator = new PlanValidator();

    private String problem(List<PlanPick> picks, int maxRepeats) {
        return planValidator
                .firstProblem(picks, List.of(MON, TUE), List.of("LUNCH"), Set.of(A, B), maxRepeats)
                .map(PlanValidator.Problem::code)
                .orElse("OK");
    }

    @Test
    void aCompleteAnswerOfOfferedRecipesWithinTheLimitPasses() {
        assertThat(problem(List.of(new PlanPick(MON, "LUNCH", A), new PlanPick(TUE, "LUNCH", B)), 1))
                .isEqualTo("OK");
        assertThat(problem(List.of(new PlanPick(MON, "LUNCH", A), new PlanPick(TUE, "LUNCH", A)), 2))
                .isEqualTo("OK");
    }

    @Test
    void anEmptyAnswerIsRefused() {
        assertThat(problem(List.of(), 2)).isEqualTo("NO_PLAN");
        assertThat(problem(null, 2)).isEqualTo("NO_PLAN");
    }

    @Test
    void aRecipeThatWasNotOfferedIsRefused() {
        assertThat(problem(List.of(new PlanPick(MON, "LUNCH", NOT_OFFERED), new PlanPick(TUE, "LUNCH", B)), 2))
                .isEqualTo("UNKNOWN_RECIPE");
    }

    @Test
    void aMissingSlotIsRefused() {
        assertThat(problem(List.of(new PlanPick(MON, "LUNCH", A)), 2)).isEqualTo("MISSING_SLOT");
    }

    @Test
    void aSlotOrDayThatWasNotAskedForIsRefused() {
        assertThat(problem(
                        List.of(
                                new PlanPick(MON, "LUNCH", A),
                                new PlanPick(TUE, "LUNCH", B),
                                new PlanPick(MON, "DINNER", A)),
                        3))
                .isEqualTo("UNEXPECTED_SLOT");
        assertThat(problem(List.of(new PlanPick(MON.plusDays(3), "LUNCH", A), new PlanPick(TUE, "LUNCH", B)), 2))
                .isEqualTo("UNEXPECTED_SLOT");
    }

    @Test
    void twoRecipesForOneSlotAreRefused() {
        assertThat(problem(
                        List.of(
                                new PlanPick(MON, "LUNCH", A),
                                new PlanPick(MON, "LUNCH", B),
                                new PlanPick(TUE, "LUNCH", B)),
                        3))
                .isEqualTo("DUPLICATE_SLOT");
    }

    @Test
    void usingARecipeMoreOftenThanAllowedIsRefused() {
        assertThat(problem(List.of(new PlanPick(MON, "LUNCH", A), new PlanPick(TUE, "LUNCH", A)), 1))
                .isEqualTo("TOO_MANY_REPEATS");
    }

    @Test
    void theSentenceForTheRetryNeverQuotesTheModel() {
        String sentence = planValidator
                .firstProblem(
                        List.of(new PlanPick(MON, "LUNCH", NOT_OFFERED)), List.of(MON), List.of("LUNCH"), Set.of(A), 2)
                .orElseThrow()
                .sentence();

        assertThat(sentence).contains(NOT_OFFERED.toString()).contains("not in the list");
    }
}
