# Poshan AI: guidance for AI agents

Read `docs/product-brief.md` and `docs/adr/` first. The ADRs are settled decisions; do not reopen them without the owner asking.

## Layout

- `poshan-api/`: Java 21, Spring Boot, Gradle. Base package `com.poshanai`, one package per module.
- `poshan-web/`: React, TypeScript, Vite, Tailwind, shadcn/ui.
- `keycloak/`: realm configuration as code. Never configure Keycloak through its console.
- `e2e/`: Playwright.
- `docs/c4/`: architecture diagrams; `sh docs/c4/render.sh` must pass.
- Deployment lives in the separate `poshan-ai-config` repository.

## Commands

- `make dev-up` / `make dev-down`: Postgres, Keycloak, Mailpit in Docker Compose.
- `make api-run`, `make web-run`: run the apps with hot reload.
- `make test`: backend and frontend tests. `make e2e`: Playwright against the Compose stack.

## Working method

**Act only on checked facts.** Read `.claude/skills/checked-facts/SKILL.md`: check library behaviour, code and external state before stating or building on it; if it cannot be checked or is a decision, grill the owner (`grilling` skill) instead of assuming.

## Versioning

One product version, computed from pull request titles. **Before titling a pull request, deciding whether a change is breaking, or touching a release, read `.claude/skills/versioning/SKILL.md`.** PR titles are Conventional Commits (`feat(scope): ...`, `!` for breaking) and CI rejects others. Never create tags, edit `CHANGELOG.md`, or put a version in `build.gradle`, `package.json` or a chart.

## Services

**Before writing or changing a `@Service`, repository, entity or transaction boundary, read `.claude/skills/service-implementation/SKILL.md`.** Services are named `*Service`, know nothing of HTTP or the caller type, depend on repositories and other modules' public services only, and use Lombok (`@Slf4j`, `@Getter`, `@RequiredArgsConstructor`) instead of hand-written boilerplate.

## Persistence

**Before adding or changing an entity, repository, query or migration, read `.claude/skills/repository-implementation/SKILL.md`.** Native SQL only for what JPA cannot express; tenant queries always take `familyGroupId`.

## Rules

- Authorization is enforced in backend services. Resolve the user from the security context, never from a request parameter.
- Every authorization feature has positive and negative tests, including another family's UUIDs.
- Never weaken a security check to make a test pass.
- Never log tokens, passwords, invitation tokens or nutrition data.
- Nutrition values are computed by the nutrition engine, never produced by an LLM.
- Every schema change is a new Flyway migration; never edit an applied one.
- API DTOs only; never expose JPA entities. Constructor injection only.
- TypeScript is strict; `any` is forbidden. Features call the server only through `src/services/api`.
- Module dependencies must match `docs/c4/03-component-api.md`; `ModularityTests` enforces this.
- npm uses the public registry through the `.npmrc` files in this repo. Do not change the global npm config.
- Report only results you observed. If a check could not run, say so.
