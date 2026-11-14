package com.poshanai.mealplanning;

import com.poshanai.ai.PlanPick;
import com.poshanai.ai.PlanRequest;
import com.poshanai.ai.PlanSuggester;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * A stand-in for the AI that the test controls: it remembers every request it gets and answers from a script, so
 * tests can make it answer well, badly or not at all. With an empty script it answers well.
 */
public class ScriptedPlanSuggester implements PlanSuggester {

    public final List<PlanRequest> requests = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedDeque<Function<PlanRequest, List<PlanPick>>> script = new ConcurrentLinkedDeque<>();
    public volatile boolean available = true;

    public void reset() {
        requests.clear();
        script.clear();
        available = true;
    }

    public void thenAnswer(Function<PlanRequest, List<PlanPick>> answer) {
        script.addLast(answer);
    }

    /** A valid answer: round-robin over the offered recipes, so no recipe is used more often than allowed. */
    public static List<PlanPick> good(PlanRequest request) {
        List<PlanPick> picks = new ArrayList<>();
        int next = 0;
        for (LocalDate day : request.days()) {
            for (String slot : request.slots()) {
                picks.add(new PlanPick(
                        day,
                        slot,
                        request.candidates()
                                .get(next++ % request.candidates().size())
                                .id()));
            }
        }
        return picks;
    }

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public String provider() {
        return "scripted";
    }

    @Override
    public String model() {
        return "test";
    }

    @Override
    public List<PlanPick> suggest(PlanRequest request) {
        requests.add(request);
        Function<PlanRequest, List<PlanPick>> next = script.pollFirst();
        return next == null ? good(request) : next.apply(request);
    }
}
