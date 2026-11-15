package com.poshanai.ai;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** The default: no provider configured, so there is no AI planning. */
@Component
@ConditionalOnProperty(prefix = "poshan.ai", name = "provider", havingValue = "disabled", matchIfMissing = true)
class DisabledPlanSuggester implements PlanSuggester {

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public String provider() {
        return "disabled";
    }

    @Override
    public String model() {
        return "none";
    }

    @Override
    public List<PlanPick> suggest(PlanRequest request) {
        throw new PlanSuggestionException("AI planning is switched off.");
    }

    @Override
    public List<SwapPick> suggestSwaps(AdaptationRequest request) {
        throw new PlanSuggestionException("AI planning is switched off.");
    }
}
