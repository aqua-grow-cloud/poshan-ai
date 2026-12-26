# Architecture

Decisions and their reasons are in [`adr/`](adr/). The planned tables are in
[`data-model.md`](data-model.md). This page describes what exists after milestone 1.

## System context

See [`c4/01-context.md`](c4/01-context.md) for the diagram. Poshan AI serves isolated family groups.
Users sign in through Keycloak. Recipes come from the owner's knowledge base; an LLM will later select
and adapt them but never produces nutrition values.

## Containers

See [`c4/02-container.md`](c4/02-container.md).

| Container | Technology | Responsibility |
|---|---|---|
| `poshan-web` | React 19, TypeScript, Vite, Tailwind, shadcn/ui, TanStack Query | User interface. Holds no tokens. |
| `poshan-api` | Java 21, Spring Boot 4, Spring Security 7, Spring Modulith | API, authorization, OIDC client, sessions |
| Keycloak | Keycloak 26, realm `poshan` | Authentication. Configured only from `keycloak/realm/`. |
| PostgreSQL | PostgreSQL 17 (CloudNativePG in the cluster) | Database `poshan` (app, sessions) and `keycloak` |
| Mailpit | Mailpit | Captures all email until a real provider is chosen (M7) |

## Authentication

Sequence diagram: [`c4/06-auth-sequence.md`](c4/06-auth-sequence.md). Decision: [ADR 0003](adr/0003-bff-authentication.md).

- The API runs Authorization Code + PKCE against Keycloak and stores tokens in a server-side session
  (Spring Session JDBC, table `spring_session`).
- The browser holds `POSHAN_SESSION` (`HttpOnly`, `SameSite=Lax`) and a readable `XSRF-TOKEN` cookie
  whose value it echoes in the `X-XSRF-TOKEN` header on state-changing requests.
- A request with `Authorization: Bearer` is validated as a JWT by a separate stateless filter chain.
- Without valid credentials every endpoint except `/actuator/health/**` answers `401` with
  `application/problem+json`. The API never redirects an API call to a login page.
- Realm roles arrive in the `roles` claim and become `ROLE_*` authorities.
- Logout: `POST /logout` clears the session and returns `{"logoutUrl": …}`; the web app navigates
  there so Keycloak ends its session too.

The web app and API must share one origin. Locally the Vite dev server proxies `/api`, `/oauth2`,
`/login` and `/logout`; in the cluster the ingress routes the same paths.

## Backend modules

Diagram and allowed dependencies: [`c4/03-component-api.md`](c4/03-component-api.md).
Each module is a package under `com.poshanai`. `ModularityTests` fails the build if a module reaches
into another module's internals or a cycle appears.

| Module | Milestone 1 content |
|---|---|
| `platform` | `SecurityConfig`, problem-details error handling, logout handler, settings |
| `identity` | `CurrentUser` (from the security context only) and `GET /api/v1/me` |

## Frontend structure

Diagram: [`c4/04-component-web.md`](c4/04-component-web.md).

```
src/app/                    shell, router, providers
src/components/ui|layout/   shared presentational components
src/features/<feature>/     one folder per feature (authentication, dashboard)
src/services/api/client.ts  the only code that calls fetch
src/utils/                  helpers
```

Every response is validated with Zod before the UI uses it. Hiding something in the UI is never an
access control.

## API

| Method | Path | Auth | Purpose |
|---|---|---|---|
| GET | `/api/v1/me` | session or bearer | Login id, email, display name, roles of the caller; whether the email is confirmed (commercial service) |
| GET | `/api/v1/version` | none | Version and commit, and whether this installation is the commercial service: the web app picks its screens by it; and whether it is a beta, where payments are only pretended |
| GET | `/api/v1/openapi` | session or bearer | OpenAPI description |
| GET | `/api/v1/family` | session or bearer | The caller's family and role (404 if none yet) |
| GET, DELETE | `/api/v1/family/members[/{userId}]` | family admin | List members; remove one (never the last admin) |
| GET, POST | `/api/v1/family/invitations` | family admin | List join links; create a member link (URL shown once) |
| POST, DELETE | `/api/v1/family/invitations/{id}[/renew]` | family admin | New link for the same invitation; revoke |
| GET, POST | `/api/v1/operator/families` | platform operator | List families; create one |
| GET | `/api/v1/operator/families/{id}` | platform operator | Family with member names and roles, and its links |
| POST, DELETE | `/api/v1/operator/families/{id}/invitations[/{invId}[/renew]]` | platform operator | Create a family-admin link; renew; revoke |
| POST | `/api/v1/operator/catalogue/import` | platform operator | Load an import file as drafts; applied whole or refused with every problem listed (422) |
| GET | `/api/v1/operator/recipes[?status=]`, `/operator/recipes/{id}` | platform operator | Review list and detail with warnings |
| POST | `/api/v1/operator/recipes/{id}/status` | platform operator | Move DRAFT, REVIEWED, PUBLISHED (or back to DRAFT) |
| GET, POST | `/api/v1/operator/ingredients[?status=]`, `/{id}`, `/{id}/status` | platform operator | Same review for ingredients |
| GET | `/api/v1/recipes[?q=&cuisine=&diet=&maxMinutes=]` | any signed-in user | Published recipes with energy per serving (null when data is missing) |
| GET | `/api/v1/recipes/{id}` | any signed-in user | A published recipe with computed nutrition per serving and in total; drafts are 404 |
| GET | `/api/v1/ingredients[?q=]`, `/api/v1/cuisines` | any signed-in user | Pickers: published ingredient names (id and name only) and the cuisines of published recipes |
| GET, PUT | `/api/v1/me/profile` | the signed-in person, only their own | Food preferences (diet, cuisines, excluded ingredients, cooking time); the PUT replaces them. No id in the path |
| GET | `/api/v1/me/meal-plan[?week=]`, `/me/meal-plan/candidates` | the signed-in person, only their own plan; needs a family | The week (Monday to Sunday) with day nutrition; the published recipes that fit their food preferences |
| PUT, DELETE | `/api/v1/me/meal-plan/entries` | the signed-in person | Put a recipe in a slot on a day (replacing what was there) or take it out; only the current week and 12 weeks ahead |
| GET | `/api/v1/me/meal-plan/ai` | the signed-in person | Whether AI planning is on and how many plans are left today |
| POST | `/api/v1/me/meal-plan/generate` | the signed-in person | The AI plans the week in the chosen slots from the recipes that fit their preferences; the answer is validated, retried once, and nothing is saved on failure. 5 per person per day (429 after) |
| GET | `/api/v1/me/adaptations`, `/me/adaptations/candidates` | the signed-in person, only their own; needs a family | Their adapted recipes; the published recipes that conflict with their ingredients or diet (and which ingredients) |
| POST | `/api/v1/me/adaptations/propose` | the signed-in person | The AI proposes swaps for one recipe; the changes are checked, retried once, and shown with nutrition before and after. Saves nothing; counts as one of the 5 AI uses a day |
| POST, DELETE | `/api/v1/me/adaptations`, `/me/adaptations/{id}` | the signed-in person | Save an adapted version from swaps (checked against their preferences, whoever proposed them); delete one, which also takes it out of their plans |
| POST | `/api/v1/join/preview` | none | What a join link is: state (valid, expired, used, revoked, not valid); for a valid link also the family name and the wording version to accept |
| POST | `/api/v1/join` | none (the link secret in the body) | Creates the login, account, consent and membership; see ADR 0009 |
| GET | `/api/v1/organisations[/{id}]` | the signed-in person; only organisations they work for (404 otherwise) | Commercial service only (ADR 0014; 404 where it is switched off): the partner organisations they work for; one with its members |
| GET, POST | `/api/v1/operator/organisations[/{id}]` | platform operator | Commercial service only: list or create partner organisations (with an owner who already has an account); one with its members |
| POST, DELETE | `/api/v1/operator/organisations/{id}/members[/{userId}]` | platform operator | Commercial service only: add or remove a member (never the last owner) |
| | **Commercial service only** (ADR 0014; 404 where it is switched off). All fields: [`openapi.json`](../poshan-web/openapi.json) | | |
| POST, GET | `/api/v1/registration[/verify]`, `/api/v1/coverage` | none | Create an account and confirm the email; does a postcode of this country get deliveries? |
| POST, GET | `/api/v1/cancellations[/{id}]` | none | Cancel a contract without signing in |
| GET | `/api/v1/markets[/{code}/legal]` | none | The countries we work in (ADR 0015); the terms, privacy notice and company details of one |
| POST | `/api/v1/coverage/requests` | signed in | Ask to be told when a postcode opens |
| GET | `/api/v1/menu/**` | none | Published plans and meals of one country, and references |
| * | `/api/v1/me/addresses`, `/dietary-profile`, `/subscriptions/**`, `/weeks/{monday}`, `/meals/**`, `/invoices`, `/meal-problems`, `/allergy-report` | the signed-in person, own data | Address, diet, subscriptions, the week with skip and swap, invoices, complaints |
| * | `/api/v1/organisations/{id}/**`, `/api/v1/verifications/**` | members of that organisation (404 otherwise) | Staff, documents, kitchens, availability, rates, earnings, statements |
| * | `/api/v1/organisations/{id}/recipes`, `/plans`, `/references`, `/api/v1/recipe-versions/**`, `/plan-versions/**`, `/content/**` | members of the nutritionist | Write recipes and plans, submit, publish |
| * | `/api/v1/organisations/{id}/delivery-offers/**`, `/runs/**` | members of the courier; a stop's address only for its driver | Answer offers, collect, drive, deliver |
| * | `/api/v1/kitchens/{id}/**` | members of that kitchen | Setup, proposals, cooking, packing, handover |
| * | `/api/v1/operator/**` (areas, figures, parameters, permissions, verifications, content, meals, refunds, allocation, cases, runs, trace, recalls, statements, audit) | platform operator with the matching staff permission | Run the service |
| GET | `/oauth2/authorization/keycloak` | none | Starts login |
| POST | `/logout` | session + CSRF | Ends the session, returns the Keycloak logout URL |
| GET | `/actuator/health`, `/liveness`, `/readiness` | none | Health, no details |

Errors use RFC 9457 problem details.

**Accounts.** The application account is created when a person authenticates: Spring Security's
`AuthenticationSuccessEvent` (once per browser login, once per bearer token) is handled by
`AccountProvisioningListener`, which creates or refreshes the account. Requests only read it. A browser
session that predates its account gets `401`, the web app shows the sign-in page, and the next login creates
it. A new login id whose email already belongs to another account is refused with `403` and an audit event
(`LOGIN_REFUSED`) instead of being linked by email.

## Environments

| Environment | How it runs | Purpose |
|---|---|---|
| Local inner loop | Docker Compose for Postgres, Keycloak, Mailpit; apps on the host | Coding and tests |
| CI | GitHub Actions; same Compose stack for browser tests | Gate for every change |
| k3d-local | k3d cluster managed by ArgoCD from `poshan-ai-config` | Deployed environment for family 1 |
| EU server | single-node k3s, same charts (milestone 7) | Required before family 2 |

Deployment diagram: [`c4/05-deployment-k3d.md`](c4/05-deployment-k3d.md). Decision: [ADR 0004](adr/0004-delivery-gitops.md).

## Tests

| Layer | Where | What it proves |
|---|---|---|
| Module boundaries | `ModularityTests` | No illegal dependency between modules |
| API integration | `*IT` with real Postgres and Keycloak containers | Valid, missing, tampered and foreign-realm tokens; PKCE; CSRF; migrations |
| Web | Vitest, Testing Library, MSW | Signed-out, signed-in, error and sign-out behaviour |
| End to end | Playwright | Real login and logout through Keycloak, cookie flags, 401 and 403; the onboarding journey (operator makes a family and admin link, admin and member join through links, a second family stays apart); the catalogue journey (a refused import, import as drafts, publish order, a family sees only published recipes with computed nutrition, send back to draft); the planning journey (a person sets preferences, plans by hand with excluded ingredients left out, lets the fake AI plan the week, and nobody else sees the plan; the development profile plans with a deterministic fake, never a real model) |

## Security assumptions in milestone 1

- Bearer tokens are accepted from any client of the `poshan` realm; audience checks are added when a
  second client exists.
- The local cluster serves plain HTTP on `*.localhost`. The session cookie becomes `Secure`
  automatically when the environment's scheme is `https`.
- Development users and all credentials in `compose.yaml` are throwaway values for local stacks.
- No tokens, cookies or personal data are logged.
