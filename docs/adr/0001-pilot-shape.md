# ADR 0001: Pilot shape and tenancy

Status: accepted (2026-11-11)

## Decision

- The pilot is ten isolated family groups, added one at a time. Each `FamilyGroup` is a tenant.
- A platform operator role (the owner) creates family groups and invites each family's admin. Keycloak self-registration is off.
- Adults only. No guardian or child features.
- People with food allergies are not onboarded. Users store a "no food allergies" declaration; the product makes no allergy-safety promise. Ingredient allergen tags are informational.
- English-only UI, no i18n library. Ingredients may carry a German shelf name for shopping lists.
- Family 2 joins only after M7 (consent, export, deletion, provider data-processing agreement, EU server).

## Consequences

- Cross-family isolation tests are mandatory on every tenant endpoint from M2.
- Every tenant-owned table carries `family_group_id`.
- From family 2 the owner is a GDPR controller; M7 is a gate, not a clean-up phase.
