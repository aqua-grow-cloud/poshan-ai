# ADR 0002: Recipes come from the knowledge base; the LLM only selects and adapts

Status: accepted (2026-11-11)

## Decision

- Recipes and ingredients originate from the owner's cooking videos through an offline `kb-pipeline` (Python, separate from the backend). Informal quantities are flagged, never silently converted.
- Every recipe and ingredient moves `DRAFT → REVIEWED → PUBLISHED`; only the operator publishes.
- Ingredient composition comes from USDA FoodData Central and the Indian Food Composition Tables, with source and version on each record.
- At runtime the LLM may select and scale published recipes, or adapt one using catalogue ingredients only. Output is structured data referencing ingredient IDs and a parent recipe ID. Anything off-catalogue is rejected. Adapted recipes are labelled as such.
- Nutrition totals are always computed by the nutrition engine from ingredient records. They are never taken from LLM or pipeline output and never stored on the recipe.
- Provider: Claude through an EU endpoint behind one provider interface. Prompts contain derived constraints only: no identity, weight or date of birth. No family data is retained for model training.
- Families cannot add their own recipes in the pilot.

## Consequences

- Meal planning is empty without the knowledge base, so milestone M0.5 runs in parallel with the foundation.
- The `ai` and `nutrition` modules never depend on each other.
