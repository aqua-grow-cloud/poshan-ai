package com.poshanai.ai;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * A deterministic planner for tests and the development stack: it walks the candidates in order and never uses a
 * recipe more often than allowed. No model, no network, no key.
 */
@Component
@ConditionalOnProperty(prefix = "poshan.ai", name = "provider", havingValue = "fake")
class FakePlanSuggester implements PlanSuggester {

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public String provider() {
        return "fake";
    }

    @Override
    public String model() {
        return "round-robin";
    }

    @Override
    public List<PlanPick> suggest(PlanRequest request) {
        List<PlanPick> picks = new ArrayList<>();
        int next = 0;
        for (LocalDate day : request.days()) {
            for (String slot : request.slots()) {
                PlanCandidate candidate =
                        request.candidates().get(next % request.candidates().size());
                picks.add(new PlanPick(day, slot, candidate.id()));
                next++;
            }
        }
        return picks;
    }

    /** The first allowed replacement for each conflicting ingredient; none allowed means leave it out. */
    @Override
    public List<SwapPick> suggestSwaps(AdaptationRequest request) {
        return request.conflicting().stream()
                .map(line -> new SwapPick(
                        line.ingredientId(),
                        request.allowedReplacements().stream()
                                .map(AdaptationRequest.Option::ingredientId)
                                .findFirst()
                                .orElse(null)))
                .toList();
    }
}
