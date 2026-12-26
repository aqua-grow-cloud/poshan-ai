# Poshan AI: product brief

**Tagline:** Eat Better. Live Healthier.

Poshan AI helps families in Germany plan healthier meals from a curated knowledge base of Indian (mainly South Indian, vegetarian) and European recipes, using ingredients available in German supermarkets and Indian stores. This brief replaces the original master prompt; where they differ, this document and the ADRs in `docs/adr/` win.

This brief describes the family pilot in Germany. The commercial service sells in more than one country, India first: see [ADR 0014](adr/0014-commercial-service.md) and [ADR 0015](adr/0015-markets.md).

## Pilot

- Ten family groups, onboarded one at a time by the platform operator (the owner). The owner's family is first; the next family joins only after milestone M7.
- Each family group is an isolated tenant. No family can see another family's data.
- Adults only. People with food allergies are not onboarded; every user confirms this in a stored declaration.
- No public sign-up. English-only user interface.
- The purpose of the pilot is feedback: does a family use it weekly, and what is missing.

## What the product does

- **Private food profile** per person: diet, cuisine preferences, excluded ingredients, maximum cooking time. No body data and no energy target ([ADR 0010](adr/0010-food-preferences-and-calories.md)).
- **Recipes** come only from the owner's knowledge base, built offline from the owner's cooking videos by an LLM-assisted pipeline and published after human review.
- **Meal plans**, weekly, personal or per household. An LLM selects and adapts published recipes; it may only use catalogue ingredients and never produces nutrition values.
- **Nutrition** is always calculated deterministically from ingredient quantities and sourced composition records; calories are calculated from protein, carbohydrate and fat (4, 4, 9 kcal per gram). Missing data is shown as missing.
- **Households** share meal plans and shopping lists. A shared meal respects every participant's exclusions without revealing whose they are.
- **Sharing** of personal information is explicit, per recipient, revocable and audited. Family or household membership is never consent.

## What it does not do in the pilot

Allergy safety features, billing, native mobile apps, household budgets, micronutrients, family-authored recipes, children's profiles, medical advice, weight-loss promises, retailer integrations.

## Principles

1. Privacy by default: the backend enforces every access decision; hiding something in the UI is not access control.
2. No invented facts: nutrition values and recipes have a traceable source.
3. Nothing manual: environments are created by one command and changed only through git.
4. Small, verifiable steps: each milestone is reviewed before the next starts.

## Milestones

| | Milestone | Outcome |
|---|---|---|
| M1 | Foundation | Login through Keycloak, skeleton UI, secured API, CI, GitOps deployment to k3d |
| M0.5 | Knowledge base (parallel) | Pipeline and about 30 published recipes |
| M2 | Identity and families | Platform operator, family groups, invitations, cross-family isolation tests |
| M3 | Catalogue and nutrition | Ingredients, nutrition engine, recipe browsing, review and publish screen |
| M4 | Preferences and personal plans | Food preferences, AI-chosen weekly plans of published recipes (by hand too), validation; adapted recipes last |
| M5 | Households and sharing | Shared meal plans, two sharing scopes |
| M6 | Shopping and feedback | Household shopping lists, meal and pilot feedback |
| M7 | Pilot readiness | Consent, export, deletion, backups, move to an EU server, then family 2 |
