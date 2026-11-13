---
name: service-implementation
description: How to write a Spring service class in poshan-api (the public `@Service` of a module, such as `ConsentService` or `UserAccountService`). Use when creating or changing a service, repository, entity, domain exception or transaction boundary, deciding what a service may depend on or how it is named, or reviewing a service for quality.
---

# Implementing a service

A **service** holds one module's business behaviour: rules, authorization decisions and transactions. It
is a plain Java component. **It does not know who calls it** (a controller, a scheduled job, another
module, a test) **and it does not know HTTP.** The web layer adapts to the service, never the reverse.
Reference implementations: `identity/ConsentService.java`, `identity/UserAccountService.java`,
`audit/AuditService.java`. Module boundaries: `docs/c4/03-component-api.md` (`ModularityTests` enforces them).

## 1. Naming and shape

- The class is named for the capability and **ends in `Service`**: `ConsentService`, `UserAccountService`,
  `FamilyInvitationService`. It lives in the module's root package; everything else is `internal`.
- Every injected field and parameter is **named after its type**: `AuditEventRepository auditEventRepository`,
  `ConsentService consentService`, `JsonMapper jsonMapper`, `Clock clock`. Never a role-name like `events`,
  `records`, `accounts`, `audit` or `json`: the reader must see what kind of thing it is. Same in tests
  (`JdbcTemplate jdbcTemplate`).
- `public class`, `private final` fields, constructor injection through Lombok
  `@RequiredArgsConstructor(access = AccessLevel.PACKAGE)`. No field injection, no setters, no static state.
- No interface for a service with one implementation. Add one only at a real seam (the LLM provider in
  `ai`, the Keycloak admin client).
- Public methods are verbs of the business (`grantNoAllergyDeclaration`, `acceptInvitation`), not
  `save`/`update`/`get`. One method is one use case.

## 2. Single responsibility

A service has **one reason to change**: one capability of one module. Test: describe it without "and".
When a class does two jobs, split it along the seam:

| Smell | Split into |
|---|---|
| Rules about one entity's state buried in the service | A method on the entity (`account.ensureActive()`, `invitation.accept(now)`) |
| Building/mapping objects inside business logic | A static factory on the entity (`ConsentRecord.granted(...)`), or a mapper class |
| Token hashing, mail text, JSON, Keycloak calls inside a use case | A separate collaborator class (`InvitationTokens`, `InvitationMailer`, `KeycloakAdminClient`) |
| "Who may do this" repeated across methods | A policy class (`FamilyPolicy.requireAdmin(membership)`) |
| A service that orchestrates 4+ collaborators | Two services, or a use-case class per workflow |

Design patterns are tools, used **only when the second case exists or the rule is already repeated**:
factory method for entities with invariants, state methods on entities for status transitions (invitation
`PENDING -> ACCEPTED/REVOKED/EXPIRED`), strategy for interchangeable providers (LLM, mail), adapter at module
edges (Keycloak, web), policy objects for authorization rules. Do not add a pattern for a single case.

## 3. What a service may depend on

Allowed:

1. Repositories of its **own** module (`internal`).
2. The **public services** of modules the architecture diagram allows.
3. Plain collaborators: `Clock`, `AuditService`, a hasher, a mapper for its own JSON, its own adapters.

Not allowed in a service:

- `EntityManager`, `JdbcTemplate`, `JdbcClient`, `DataSource`: persistence goes through a repository.
- **Any web or framework-edge type**: `Authentication`, `HttpServletRequest`, `HttpStatus`, `ResponseEntity`,
  `@AuthenticationPrincipal`. Services take plain domain inputs (`CurrentUser`, `AccountView`, ids,
  records) and throw domain exceptions (section 6).
- Another module's repository or entity.
- `Instant.now()`, `System.currentTimeMillis()`, `UUID.randomUUID()`: use the injected `Clock` and
  `Ids.newId()` (UUIDv7).

The conversion from the web world to the plain world happens once, at the edge: a controller takes Spring's
`Authentication`, calls `CurrentUserMapper.toCurrentUser(authentication)` (the only code that knows the token
claims) and passes the `CurrentUser` to the service, e.g.
`userAccountService.find(currentUserMapper.toCurrentUser(authentication))`. This is explicit on purpose: no
argument resolver or other hidden step creates data or resolves accounts behind the controller's back.

## 4. Entities and repositories

The full rules for entities, repositories, queries and migrations are in
`.claude/skills/repository-implementation/SKILL.md`; the points a service author needs:

- Entities and repositories live in `internal` and never leave it. Services return **views** (records such
  as `AccountView`). Never return or accept a JPA entity across a module line.
- Entities with application-assigned ids extend `platform.AssignedIdEntity` (plain-insert `save()`); entities
  that are edited also carry `@Version`. Create them through a static factory, not a public constructor.
- Repositories extend `Repository<E, UUID>` and declare **only the methods the service needs**. Insert-only
  data (audit) gets a repository with only `save`.
- Entities guard their own invariants and take time as a parameter. No setters, no `Instant.now()`.
- **Tenant data:** every repository method on a tenant table takes `familyGroupId` as a parameter, resolved
  from the caller's membership, never from the request (`docs/data-model.md`).

## 5. Transactions

- `@Transactional` on public methods, `readOnly = true` on queries. One transaction per use case.
- The audit row is written in the same transaction as the action: `AuditService.record(...)` is
  `MANDATORY`, so forgetting the transaction fails loudly.
- Do not call a `@Transactional` method of the same class from inside the class. Do not make network calls
  (Keycloak, mail) inside a database transaction.

## 6. Authorization and errors

- Authorization is enforced **in the service**, using the resolved caller, never an id from the request.
- Fail with a **domain exception** from `platform`, never an HTTP one:

| Exception | Meaning | HTTP (mapped only in `GlobalExceptionHandler`) |
|---|---|---|
| `InvalidInputException` | a rule only the service can check | 400 |
| `ResourceNotFoundException` | missing, or **another family's id** | 404 |
| `OperationNotAllowedException` | known caller, wrong role/disabled | 403 |
| `BusinessRuleViolationException` | valid but conflicts with state | 409 |

- Messages are fixed text: never echo request content, tokens, emails or another family's data.
- Request *shape* is validated on the request DTO (`@Valid`); *rules* in the service.

## 7. Lombok, logging, constants

- Lombok removes boilerplate: `@Getter` (on entities and value classes, never `@Data` or `@Setter` on
  entities), `@RequiredArgsConstructor`, `@NoArgsConstructor(access = PROTECTED)` for JPA. Records need none.
- Never hand-write a getter, a constructor that only assigns fields, or a `LoggerFactory.getLogger` field:
  annotate the class with `@Slf4j` and use `log`.
- Log decisions and failures in words, at the right level (`info` for business events, `warn` for refused
  requests, `error` for unexpected failures). **Never log tokens, passwords, invitation tokens, emails of
  invitees or nutrition data.** Audit events, not logs, are the record of who did what.
- Domain wordings, versions and limits live in their own type (`ConsentTexts`), not as public constants on a
  service. Configuration comes from `PoshanProperties`, not `@Value`.

## 8. Tests

- Behaviour through the real stack (`IntegrationTest`: Postgres and Keycloak in Testcontainers), including
  negative cases: no token, wrong role, another family's UUIDs.
- Pure logic (hashing, expiry, state transitions) in plain unit tests with a fixed `Clock`.
- A service that writes audit events has a test that the event exists and holds no secrets.

## Checklist before opening the pull request

- [ ] Name ends in `Service`; every field/parameter is named after its type; Lombok constructor; no hand-written getters or logger.
- [ ] No web/security type and no HTTP exception inside the service or its collaborators.
- [ ] One responsibility; entity rules on the entity; factories for creation; patterns only where a second case exists.
- [ ] No `EntityManager`/`JdbcTemplate`; no other module's repository or entity.
- [ ] Time and ids from `Clock` and `Ids`; transaction = the use case; audit inside it; no network call inside it.
- [ ] Caller from the security context via `CurrentUserMapper` in the controller; tenant id is a repository parameter.
- [ ] Negative tests, `ModularityTests`, and `./gradlew spotlessApply check` are green.
