package com.poshanai.mealplanning;

import com.poshanai.ai.AdaptationRequest;
import com.poshanai.ai.PlanPick;
import com.poshanai.ai.PlanRequest;
import com.poshanai.ai.PlanSuggester;
import com.poshanai.ai.SwapPick;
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
    public final List<AdaptationRequest> swapRequests = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedDeque<Function<AdaptationRequest, List<SwapPick>>> swapScript =
            new ConcurrentLinkedDeque<>();
    public volatile boolean available = true;

    public void reset() {
        requests.clear();
        script.clear();
        swapRequests.clear();
        swapScript.clear();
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

    public void thenSwaps(Function<AdaptationRequest, List<SwapPick>> answer) {
        swapScript.addLast(answer);
    }

    /** A valid answer: the first allowed replacement for every conflicting ingredient. */
    public static List<SwapPick> goodSwaps(AdaptationRequest request) {
        return request.conflicting().stream()
                .map(line -> new SwapPick(
                        line.ingredientId(),
                        request.allowedReplacements().get(0).ingredientId()))
                .toList();
    }

    @Override
    public List<SwapPick> suggestSwaps(AdaptationRequest request) {
        swapRequests.add(request);
        Function<AdaptationRequest, List<SwapPick>> next = swapScript.pollFirst();
        return next == null ? goodSwaps(request) : next.apply(request);
    }
}
