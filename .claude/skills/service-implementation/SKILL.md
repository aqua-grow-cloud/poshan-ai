---
name: service-implementation
description: How to write a Spring service class in poshan-api (the public `@Service` of a module, such as `Consents` or `UserAccounts`). Use when creating or changing a service, repository, entity or transaction boundary, deciding what a service may depend on, or reviewing a service for quality.
---

# Implementing a service

A **service** is the public entry point of a module's behaviour. Other modules call it; controllers in the
same module call it. It is where business rules, authorization and transactions live. Reference
implementations: `identity/Consents.java`, `identity/UserAccounts.java`, `audit/AuditLog.java`.

Module boundaries are in `docs/c4/03-component-api.md`; `ModularityTests` enforces them.

## 1. Shape

- One `@Service` class per capability, named for what it does (`Consents`, `FamilyInvitations`), in the
  module's root package. Everything else in the module is `internal`.
- `public class`, **package-private constructor**, constructor injection, `private final` fields. No
  field injection, no setters, no static state.
- No interface for a service that has one implementation. Add one only at a real seam (for example the
  LLM provider in the `ai` module, or the Keycloak admin client).
- Public methods are verbs of the business (`grantNoAllergyDeclaration`, `acceptInvitation`), not
  `save`/`update`/`get`. Keep each method one use case; if it needs a paragraph of comments, split it.

## 2. What a service may depend on

Allowed:

1. Repositories of its **own** module (`internal` package).
2. The **public services** of modules the architecture diagram allows.
3. Plain collaborators: `Clock`, `AuditLog`, a password/token hasher, a mapper for its own JSON.

Not allowed in a service (move it into a repository or an adapter class):

- `EntityManager`, `JdbcTemplate`, `JdbcClient`, `DataSource`: persistence goes through a repository.
  If `save()` seems to need `EntityManager.persist`, the entity is missing `AssignedIdEntity` (section 3).
- `HttpServletRequest`, `Authentication`, `HttpStatus` or other web types in business logic. The one
  exception is a method that resolves the caller (`UserAccounts.resolve(Authentication)`).
- Another module's repository or entity.
- `Instant.now()`, `System.currentTimeMillis()`, `UUID.randomUUID()`: use the injected `Clock` and
  `Ids.newId()` (UUIDv7).

## 3. Entities and repositories

- Entities and repositories live in `internal` and never leave it. Services return **views**: records
  such as `AccountView`, or small value types. Never return or accept a JPA entity across a module line.
- Entities with application-assigned ids extend `platform.AssignedIdEntity`. This makes `save()` a plain
  insert. Entities that are edited also carry `@Version`.
- Repositories extend `Repository<E, UUID>` and declare **only the methods the service needs**
  (`save`, a few finders). Use `JpaRepository` only when the module genuinely needs the whole API.
  Insert-only data (audit) gets a repository with only `save`.
- Entities guard their own invariants (`syncFromIdentityProvider`, state transitions) and take time as a
  parameter. They have no setters and no `Instant.now()`.
- **Tenant data:** every repository method on a tenant table takes `familyGroupId` as a parameter,
  resolved from the caller's membership, never from the request. See `docs/data-model.md`.

## 4. Transactions

- `@Transactional` on public methods, `readOnly = true` on queries. One transaction per use case.
- The audit row is written in the same transaction as the action: call `AuditLog.record(...)` inside
  the method. It is `MANDATORY`, so forgetting the transaction fails loudly.
- Do not call a `@Transactional` method of the same class from inside the class (the proxy is
  bypassed). Do not make network calls (Keycloak, mail) inside a database transaction: do the database
  work, commit, then call out, or use the outbox pattern when it must not be lost.

## 5. Authorization and errors

- Authorization is enforced **in the service**, not only in the controller. Take the resolved caller
  (`AccountView`, a family membership), never an id from the request, to decide what is allowed.
- Foreign tenant ids -> `ApiProblem.notFound`; wrong role -> `ApiProblem.forbidden`; bad input ->
  `ApiProblem.badRequest`; rule violations -> `ApiProblem.conflict`. The detail is fixed text: never echo
  request content, tokens, emails or another family's data.
- Validate shape in the request DTO (`@Valid`); validate **rules** in the service.
- Never log tokens, passwords, invitation tokens or nutrition data.

## 6. Constants and content

Wordings, versions and limits that are domain content go in their own type (`ConsentTexts`), not as
public constants on a service. Configuration comes from `PoshanProperties`, not `@Value`.

## 7. Tests

- Behaviour is tested through the real stack (`IntegrationTest`: Postgres and Keycloak in
  Testcontainers), including the negative cases: no token, wrong role, another family's UUIDs.
- Pure logic (hashing, expiry, state transitions) gets plain unit tests with a fixed `Clock`.
- A service that writes audit events has a test that the event exists and contains no secrets.

## Checklist before opening the pull request

- [ ] Constructor-injected, package-private constructor, no `EntityManager`/`JdbcTemplate`.
- [ ] No entity crosses the module boundary; no other module's repository is used.
- [ ] Time and ids come from `Clock` and `Ids`.
- [ ] Transaction boundary is the use case; audit inside it; no network call inside it.
- [ ] Caller comes from the security context; tenant id is a repository parameter.
- [ ] Negative tests exist, `ModularityTests` passes, `./gradlew spotlessApply check` is green.
