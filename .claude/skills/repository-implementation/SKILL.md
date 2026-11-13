---
name: repository-implementation
description: How to write persistence code in poshan-api - JPA entities, Spring Data repositories, queries (derived, JPQL, native SQL), Flyway migrations and tenant-scoped data access. Use when adding or changing an entity, repository, query, table or migration, deciding whether native SQL is justified, or reviewing data-access code. Services that use repositories are covered by the service-implementation skill.
---

# Implementing data access

Persistence is Spring Data JPA over PostgreSQL; **Flyway owns the schema** (`ddl-auto: validate`). Entities
and repositories live in a module's `internal` package and are used only by that module's services
(`.claude/skills/service-implementation/SKILL.md`). Reference code: `identity/internal/*`,
`audit/internal/*`, `docs/data-model.md`, ADR 0006.

## 1. Entities

- Name is the business noun (`UserAccount`, `ConsentRecord`), annotated `@Entity` with
  `@Table(schema = "<module>", name = "<table>")`. One Postgres schema per module.
- Application-assigned UUIDv7 ids: extend `platform.AssignedIdEntity` (makes `save()` a plain insert) and
  create ids with `Ids.newId()` inside the factory. Editable entities also carry `@Version`.
- Create through a **static factory** with a named intent (`ConsentRecord.granted(...)`,
  `AuditEvent.occurred(...)`); the constructor is private. JPA's no-arg constructor is
  `@NoArgsConstructor(access = PROTECTED)`.
- Lombok `@Getter` only. **No `@Setter`, no `@Data`.** State changes are methods that name the business
  event and guard their own rules (`account.ensureActive()`, `invitation.accept(now)`); they take time as a
  parameter, never call `Instant.now()`.
- Columns that must never change after insert are `updatable = false`. Enums are stored as text
  (`@Enumerated(EnumType.STRING)`) with a `CHECK` constraint in the migration.
- Other modules are referenced by **id only** (`UUID userId`), never by an entity relationship across a
  module boundary. Inside a module prefer ids too; add `@ManyToOne(fetch = LAZY)` only when a use case
  really needs the graph. Never `EAGER`, never `CascadeType.REMOVE` on tenant data.
- Every tenant table carries `family_group_id` directly (`docs/data-model.md`).
- Never expose an entity outside `internal`; services map to views.

## 2. Repositories

- `interface XRepository extends Repository<X, UUID>` declaring **only the methods the service uses**.
  `JpaRepository` only when a module genuinely needs the full API. Insert-only data (audit) exposes just
  `save`.
- Named `<Entity>Repository`; the injected field is `userAccountRepository` (named after its type).
- Prefer, in this order: **derived query** (`findByExternalSubject`) -> **JPQL `@Query`** -> **native SQL**.
  Methods that return one thing return `Optional`, never `null`; "does it exist" is `existsBy...`, not
  `count() > 0`.
- **Tenant guard:** every method on a tenant table takes `familyGroupId` as a parameter and uses it in the
  predicate (`findByIdAndFamilyGroupId`). A repository method that returns tenant rows without it is a bug.
  The id comes from the caller's membership in the service, never from the request. No Hibernate filter,
  no RLS in the pilot (ADR 0005); the mandatory cross-family negative tests are the safety net.
- Reads for display project into **records or interfaces**, not whole entities, when only a few columns are
  needed. Avoid N+1: fetch what a use case needs in one query (`join fetch` or a projection). Lists are plain
  arrays in M2; when paging is added, use `Pageable` in the repository and a hard maximum page size.
- Never concatenate strings into a query. Bind every value with `@Param`.

## 3. When native SQL is justified

Native SQL is the exception, allowed **only** for an operation JPA cannot express, and the reason is written
in a comment on the method:

| Justified | Not justified |
|---|---|
| Atomic insert-if-absent (`INSERT ... ON CONFLICT DO NOTHING`), as in `UserAccountRepository.insertIfAbsent`: concurrent first requests must not create duplicates, and a unique-violation inside a JPA transaction would poison it | A plain select or update (use a derived query or JPQL) |
| Bulk update/delete that must not load rows | "It is easier to write the SQL" |
| Postgres features JPQL lacks (`jsonb` operators, `SKIP LOCKED`, window functions) | Joins that a projection or `join fetch` can do |

A native query **still follows the rules of the entity**: it takes ids and timestamps as parameters from
`Ids.newId()` and the injected `Clock` (not database `now()`), lists its columns explicitly, and is covered
by an integration test that proves the behaviour it exists for (for the upsert: several simultaneous first
requests produce one row). `@Modifying` queries that change data run inside the service's transaction.

## 4. Flyway migrations

- Location `poshan-api/src/main/resources/db/migration`, named `V<n>__<what>.sql`, one logical change each.
  **Never edit an applied migration**; fix forward with a new one.
- Create schema objects with explicit schema names (`identity.user_account`). Primary keys are `UUID`
  without defaults (the application assigns them); `created_at`/`updated_at` are `timestamptz`; mutable
  tables have `version BIGINT NOT NULL DEFAULT 0`.
- Constraints belong in the database as well as in code: `NOT NULL`, `UNIQUE` (including partial and
  `lower(email)` indexes from `docs/data-model.md`), `CHECK` for enums, foreign keys. An index for every
  foreign key and every tenant lookup.
- **Rollback rule** (versioning skill): the previous release must still run against the migrated database.
  Add columns nullable or defaulted; never drop, rename or retype something the previous release uses -
  stop using it in one release, remove it in the next. A migration that cannot satisfy this makes the pull
  request breaking (`!`).
- No data migration mixed with a schema change of a hot table; backfill in a separate migration.

## 5. Transactions and concurrency

- The service owns the transaction; repositories are not `@Transactional` themselves.
- Concurrency is settled in the database: unique constraints for "at most one", `@Version` for lost updates
  (map `ObjectOptimisticLockingFailureException` to a `BusinessRuleViolationException`), atomic SQL for
  insert-if-absent. Never rely on "check then insert" in Java alone.
- Never hold a transaction open across a network call.

## 6. Tests

- Repositories and queries are tested through the real stack (`IntegrationTest`: Postgres in Testcontainers),
  not an in-memory database or mocks.
- Every query with a tenant parameter has a test with **another family's UUIDs** that returns nothing.
- Constraints that carry a rule (unique, check, insert-only trigger) have a test that the violation is
  refused.
- `PlatformIT` checks every migration on the classpath applied successfully; a new migration needs no edit
  there.

## Checklist before opening the pull request

- [ ] Entity: factory, `@Getter` only, `updatable = false` where fixed, time passed in, ids from `Ids`.
- [ ] Repository: only needed methods, derived/JPQL first, `Optional`/`existsBy`, tenant id parameter.
- [ ] Any native query has the reason in a comment, takes ids and times as parameters, and has a test for it.
- [ ] Migration: new file, explicit schema, constraints and indexes, previous release still works.
- [ ] Negative tests with another family's UUIDs; `ModularityTests` and `./gradlew spotlessApply check` green.
