package com.poshanai.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class FakePlanSuggesterTest {

    private final FakePlanSuggester fake = new FakePlanSuggester();

    @Test
    void fillsEverySlotAndNeverUsesARecipeMoreOftenThanAllowedWhenEnoughRecipesExist() {
        List<PlanCandidate> candidates = IntStream.range(0, 7)
                .mapToObj(i -> new PlanCandidate(UUID.randomUUID(), "Recipe " + i, "Any", 20, List.of()))
                .toList();
        List<LocalDate> days = IntStream.range(0, 7)
                .mapToObj(i -> LocalDate.parse("2026-11-16").plusDays(i))
                .toList();

        List<PlanPick> picks = fake.suggest(new PlanRequest(candidates, days, List.of("LUNCH", "DINNER"), 2, null));

        assertThat(picks).hasSize(14);
        Map<UUID, Integer> uses = new HashMap<>();
        picks.forEach(pick -> uses.merge(pick.recipeId(), 1, Integer::sum));
        assertThat(uses.values()).allMatch(count -> count <= 2);
        assertThat(picks.stream().map(pick -> pick.date() + pick.slot()).distinct())
                .hasSize(14);
    }

    @Test
    void isAvailableAndSaysWhatItIs() {
        assertThat(fake.available()).isTrue();
        assertThat(fake.provider()).isEqualTo("fake");
    }

    @Test
    void swapsUseTheFirstAllowedReplacementOrLeaveTheIngredientOut() {
        UUID ghee = UUID.randomUUID();
        UUID oil = UUID.randomUUID();

        List<SwapPick> withOptions = fake.suggestSwaps(new AdaptationRequest(
                "Jeera rice",
                List.of(new AdaptationRequest.Line(ghee, "Ghee", java.math.BigDecimal.TEN)),
                List.of(new AdaptationRequest.Option(oil, "Oil")),
                null));
        List<SwapPick> withoutOptions = fake.suggestSwaps(new AdaptationRequest(
                "Jeera rice",
                List.of(new AdaptationRequest.Line(ghee, "Ghee", java.math.BigDecimal.TEN)),
                List.of(),
                null));

        assertThat(withOptions).containsExactly(new SwapPick(ghee, oil));
        assertThat(withoutOptions).containsExactly(new SwapPick(ghee, null));
    }
}
