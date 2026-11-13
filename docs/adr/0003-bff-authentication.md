# ADR 0003: Browser authentication through a backend-for-frontend

Status: accepted (2026-11-11)

## Decision

- Keycloak authenticates users; one realm per environment. The application stores the identity provider's id for each person as the account's login id and owns all authorization.
- `poshan-api` is the OIDC client: it runs Authorization Code + PKCE as a confidential client and keeps tokens in a server-side session stored in Postgres (Spring Session JDBC).
- The browser holds only an `HttpOnly`, `SameSite=Lax` session cookie. State-changing requests carry a CSRF token.
- Requests with an `Authorization: Bearer` header are handled by a second, stateless filter chain that validates the JWT. This serves integration tests and future non-browser clients.
- API requests without valid credentials get `401` with a problem+json body, never a redirect.

## Alternatives considered

Tokens in the single-page app (`oidc-client-ts`): simpler and stateless, but tokens are reachable by any cross-site scripting bug. Rejected because the product holds health-related data and has no dedicated security team.

## Consequences

- The web app and API must be served from one origin (ingress routing in the cluster, Vite proxy locally).
- Sessions are server state; they live in Postgres so the API stays restartable.
