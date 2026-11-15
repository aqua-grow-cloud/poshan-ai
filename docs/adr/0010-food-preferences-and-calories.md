# ADR 0010: Food preferences only, calories from macros, plans of whole recipes

Status: accepted (2026-11-14)

## Decision

Decided by the owner while planning milestone M4. This amends the product brief and the M4 part of the data
model; it does not change ADRs 0001 to 0009 except where noted.

- **No body data.** The pilot does not store date of birth, height, weight, activity level, fitness goal or an
  energy target. A person's profile holds only what they like and avoid: diet (any, vegetarian, vegan), cuisine
  preferences, excluded ingredients (by catalogue ID) and a maximum cooking time. The app does not track or
  judge how much anyone eats. Consequently there is no health-data consent screen in the pilot; the profile is
  private to its owner by default (not even the operator reads it) and is never part of what a family shares
  until M5 defines sharing. ADR 0006's "weight is one current value" is moot.
- **Calories are calculated from the macros for every recipe**: 4 kcal per gram of protein, 4 per gram of
  carbohydrate, 9 per gram of fat; fibre is not counted separately, and the page says so. The sourced kcal value
  of an ingredient is still accepted in the import file and kept, but it is not used or shown. Calories are
  missing when a protein, carbohydrate or fat value is missing; a missing value is never read as zero.
- **A plan entry is a recipe as written**: no portion scaling by the app or by the AI.
- **The AI chooses recipes by ID from a deterministic candidate list.** Preferences (including excluded
  ingredients) filter the list before the AI sees it; the AI receives recipe IDs, names, cuisines, times and diet
  tags, never identity or profile data. Its answer is validated by us (allowed IDs, complete slots, repeat
  limit); if it fails twice the user is told and nothing is saved. A person may also build or change a week by
  hand. Nutrition is computed by the nutrition engine, never by the AI (ADR 0002 unchanged).
- **Claude is reached by a direct API key for now**, behind a provider interface. The EU route required by
  ADR 0002 (for example AWS Bedrock or Google Vertex in an EU region) replaces it before family 2 joins (the M7
  gate). Until then only the owner's own family uses the pilot and prompts carry no personal data.

## Consequences

- Smaller, less sensitive M4: no special-category data, no consent flow; the `profile` schema still isolates
  personal preferences from other modules.
- Displayed calories change for existing recipes (macro-based instead of sourced). The API shape is unchanged.
- Adapted recipes (AI-made variants of a catalogue recipe) remain possible later, as the last part of M4, and
  would use the same validation.
- If body data or energy targets are wanted later, that is a new decision with its own consent and ADR.

## Implementation notes (added with the AI planning pull request)

- Claude is called directly over HTTP (one request to the Messages API with a single `submit_plan` tool) instead of
  through the official Java SDK, whose artifact is a 43 MB Kotlin library for what is one JSON request. The request and
  response shapes come from Anthropic's documentation and are tested against a stub; they have not yet been exercised
  against the live service. Forced tool use is not requested because the documentation lists models that refuse it, so a
  reply without the tool call counts as a failed attempt.
- The provider is chosen by `poshan.ai.provider` (`disabled` by default, `fake` in the development profile, `claude`
  with `ANTHROPIC_API_KEY`). A request to the provider is never made inside a database transaction.

## Adapted recipes (added with the pull request that lets the AI propose changes)

- The AI may only **swap or leave out the ingredients of one recipe that conflict with the person** (one they avoid,
  or one that breaks their diet), choosing each replacement from published catalogue ingredients. Amounts and steps
  stay as in the original. The description of the changes is written by our code, never by the AI.
- A request to the provider contains this recipe's name, its conflicting ingredients with their amounts, and the
  names of the allowed replacements (every published ingredient that fits the person, so the avoided ones are left
  out). It does not contain who the person is, their other ingredients to avoid, or any other recipe. This is the
  one place where an ingredient the person avoids is named to the provider; it is named without them.
- The AI's answer is checked by the same rules that check a request to save (the changes cover exactly the
  conflicting ingredients, each replacement is published and fits, something is left to cook); a refused answer is
  retried once; otherwise nothing is proposed. Saving checks the changes again, whoever proposed them.
- A proposal counts as one of the person's 5 AI uses a day, like planning a week, successful or not.
- An adapted recipe is private to its owner (never in the public list, the operator's review, or another person's
  picker, plan or lookup, including family members) and is removed with the person's data in milestone M7.
