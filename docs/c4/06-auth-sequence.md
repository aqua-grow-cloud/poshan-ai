# Login and logout sequence (BFF flow)

```mermaid
sequenceDiagram
    autonumber
    actor U as User (browser)
    participant W as poshan-web
    participant A as poshan-api
    participant K as Keycloak
    participant D as Postgres (sessions)

    U->>W: Open app
    W->>A: GET /api/v1/me
    A-->>W: 401 problem+json (no session)
    W-->>U: Show "Sign in"
    U->>A: GET /oauth2/authorization/keycloak
    A->>D: Create session (state, PKCE verifier)
    A-->>U: 302 to Keycloak with code_challenge
    U->>K: Authenticate
    K-->>U: 302 to /login/oauth2/code/keycloak?code=...
    U->>A: Callback with code
    A->>K: Exchange code + code_verifier + client secret
    K-->>A: ID token, access token, refresh token
    A->>D: Store tokens in session
    A-->>U: 302 to app, Set-Cookie session (HttpOnly, SameSite=Lax)
    U->>W: Load app
    W->>A: GET /api/v1/me (cookie)
    A->>D: Load session
    A-->>W: 200 subject, email, displayName, roles
    W-->>U: Dashboard

    Note over U,A: State-changing requests also carry the CSRF token header

    U->>W: Click "Sign out"
    W->>A: POST /logout (cookie + CSRF token)
    A->>D: Delete session
    A-->>U: 302 to Keycloak end-session
    K-->>U: 302 back to app, signed out
```

Tokens never reach browser JavaScript: the browser holds only the session cookie. Requests that carry an `Authorization: Bearer` header take the second security filter chain, which validates the JWT against Keycloak's keys and uses no session; that path exists for integration tests and future non-browser clients. API requests without a valid session or token get `401`, never a redirect, so the SPA decides when to start login.
