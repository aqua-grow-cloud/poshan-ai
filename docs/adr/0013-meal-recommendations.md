# ADR 0013: Meal recommendations are deterministic and store nothing

Status: accepted (2026-12-05)

## Decision

Decided by the owner when planning "What should I eat next?". It builds on ADR 0010 and does not change it.

- **Recommendations are computed, not generated.** `GET /api/v1/me/meal-plan/recommendations` orders the recipes
  that already fit the caller's food preferences (`PlanCandidates`, the same rule as hand-picking and AI planning).
  No model is called, so the endpoint costs none of the 5 daily AI uses and works with the provider disabled.
- **Order:** recipes the person has not planned within 14 days of the day come first; at breakfast recipes of 30
  minutes or less come before slower ones; the rest is ordered by a value that depends only on the person, the day
  and the recipe, so a day's picks are stable and tomorrow's differ. Preferences are filters, never a ranking: a
  cuisine the person left out is never suggested.
- **The next slot follows the clock in Germany:** breakfast until 10:30, lunch until 15:00, snack until 17:00,
  dinner until 21:00, then tomorrow's breakfast. Without a slot in the request, the first slot of the day that is
  not yet filled, from that moment on.
- **Reasons are fixed text written by our code** (diet tags, minutes, whether it is in the recent plans), never by
  an AI. At most 6 picks.
- **Nothing is stored.** There is no table for rejected or liked recipes and no migration. "Show another" pages
  through the picks in the client. Remembering "not for me" and ratings belongs to the feedback module (M6).
- **Adding a pick to the plan is the existing `PUT /api/v1/me/meal-plan/entries`**, which checks again that the
  recipe fits.

## Consequences

- A person whose preferences leave no recipe gets an empty list, and the web shows a link to the food preferences.
- Re-ranking with the self-hosted model (ADR 0011) is possible later on the already filtered list; it would be a
  new decision.
- The recipe list is loaded for every request. With a pilot-sized catalogue this is cheap; it has not been
  measured, and a cache is the next step if a dashboard visit proves slow.
