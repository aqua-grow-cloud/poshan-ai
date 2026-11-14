package com.poshanai.ai;

import java.util.List;

/**
 * Chooses recipes for a week. One interface so the provider can change (a direct key now, an EU route later)
 * without touching the planning rules. The answer is only a suggestion: the caller validates every pick.
 */
public interface PlanSuggester {

    /** False when no provider is configured; planning then says the AI is switched off. */
    boolean available();

    /** For the record of a generation: which provider and model answered. Never contains a key. */
    String provider();

    String model();

    List<PlanPick> suggest(PlanRequest request);
}
