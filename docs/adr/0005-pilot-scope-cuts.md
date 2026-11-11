# ADR 0005: Scope deferred beyond the pilot

Status: accepted (2026-11-11)

## Decision

Not built during the pilot:

1. Subscription and billing.
2. Terraform (one small module when the EU server is introduced).
3. PostgreSQL row-level security; replaced by mandatory cross-family negative tests. The schema keeps `family_group_id` on every tenant table so it can be added later.
4. Household budgets.
5. Micronutrients: only energy, protein, carbohydrate, fat and fibre.
6. Users in more than one household (the schema allows it; a unique index forbids it for now).
7. Native mobile apps: responsive web only.
8. Allergy features and the allergy sharing scope.
9. Sharing scopes beyond `FOOD_PREFERENCES` and `MEAL_PLAN`.
10. Internationalisation.

Kept: the `audit` module, because consent and sharing depend on it; a `feedback` module, because feedback is the purpose of the pilot.

## Module boundaries

A single Gradle project with one package per module. A Spring Modulith verification test fails the build on any dependency not shown in `docs/c4/03-component-api.md`.
