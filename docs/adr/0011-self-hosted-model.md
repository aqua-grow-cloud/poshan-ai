# ADR 0011: The AI runs in the cluster (Ollama), not at a hosted provider

Status: accepted (2026-11-15)

## Decision

Decided by the owner after the Anthropic account could not be used: **the model runs inside the cluster with
Ollama.** This replaces the provider line of [ADR 0002](0002-knowledge-base-grounded-recipes.md) ("Claude through
an EU endpoint"); the rest of ADR 0002 and ADR 0010 stand.

- **Provider:** `poshan.ai.provider=ollama`. The API calls `POST /api/chat` on the in-cluster Service `ollama`
  (port 11434) with `stream:false`, `think:false`, and a JSON schema in `format`, so the reply can only be the
  shape and the values we allow. Recipes and ingredients are sent under short labels (R1, I2, O3), mapped back
  in the adapter. At most 80 recipes are sent so the prompt fits the context window.
- **Model:** `qwen3:1.7b`, chosen by the owner. It is small: answers can be valid but poor. Our checks (allowed
  ids only, complete slots, repeat limit, one retry) catch invalid answers, not poor ones. A larger model is a
  one-line chart value (`ollama.model`); nothing in the API changes.
- **Data:** nothing leaves the cluster, so ADR 0010's "EU route before the second family" condition for the AI
  provider no longer applies. What the AI sees is unchanged: recipe names, cuisines, times, diet tags and the
  ingredients of one recipe, never anything about a person.
- **Speed:** CPU only (the cluster cannot reach the host GPU). Measured: about 7.6 tokens per second, 15 s for a
  tiny request including model load. Timeout is 180 s in the cluster.
- **Availability:** the page offers AI planning only if the server answers and the model is downloaded.
- **Claude stays** as a selectable provider (`disabled`, `fake`, `claude`, `ollama`). It has never run against
  the live service.
- The AI still only suggests. Nutrition is computed by the engine, never by a model.
