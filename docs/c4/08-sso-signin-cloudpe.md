# SSO flow on cloudpe: sign in, token exchange, sign out

```mermaid
sequenceDiagram
    autonumber
    actor U as User (browser)
    participant N as ingress-nginx
    participant A as poshan-api
    participant K as Keycloak (realm poshan)
    participant D as Postgres (sessions)

    U->>N: GET https://app.poshan.online/
    N-->>U: poshan-web (SPA)
    U->>N: GET app.poshan.online/api/v1/me
    N->>A: forward
    A-->>U: 401 problem+json (no session)
    U->>N: GET app.poshan.online/oauth2/authorization/keycloak
    N->>A: forward
    A->>D: create session (state, PKCE verifier)
    A-->>U: 302 https://sso.poshan.online/realms/poshan/protocol/openid-connect/auth?redirect_uri=https://app.poshan.online/login/oauth2/code/keycloak
    U->>N: GET sso.poshan.online/realms/poshan/... (only /realms/poshan and /resources are routed)
    N->>K: forward (X-Forwarded-Host sso.poshan.online)
    K-->>U: login page
    U->>K: email + password (first time: change the temporary password)
    K-->>U: 302 https://app.poshan.online/login/oauth2/code/keycloak?code=...
    U->>N: callback on app.poshan.online
    N->>A: forward /login/oauth2/code/keycloak
    A->>K: POST /realms/poshan/protocol/openid-connect/token (code, code_verifier, client secret) via http://keycloak.keycloak:8080
    K-->>A: ID, access and refresh tokens (issuer https://sso.poshan.online/realms/poshan)
    A->>A: validate issuer and signature (JWKS)
    A->>D: store tokens in the session
    A-->>U: 302 to app, Set-Cookie session (HttpOnly, Secure, SameSite=Lax)
    U->>N: GET app.poshan.online/api/v1/me (cookie)
    N->>A: forward
    A-->>U: 200 loginId, email, roles

    Note over U,K: Sign out: POST /logout on the app host, then 302 to Keycloak end-session on sso.poshan.online, then back to https://app.poshan.online/

    U->>N: POST app.poshan.online/logout (cookie + CSRF)
    N->>A: forward
    A->>D: delete session
    A-->>U: 302 sso.poshan.online/realms/poshan/protocol/openid-connect/logout
    U->>K: end session
    K-->>U: 302 https://app.poshan.online/
```

Two hosts, two jobs. The browser only sees `sso.poshan.online` on the login and logout pages; every callback and API call stays on `app.poshan.online`, so the redirect URIs in the Keycloak client `poshan-web` are the app's (`https://app.poshan.online/login/oauth2/code/keycloak` and `https://app.poshan.online/*` after logout). The API talks to Keycloak inside the cluster (`KEYCLOAK_INTERNAL_URL`); because the realm's `frontendUrl` is fixed, the tokens carry the public issuer `https://sso.poshan.online/realms/poshan` regardless of which address the API used. Failure modes seen in practice: a redirect URI that names the wrong host gives "Invalid parameter: redirect_uri"; an empty client secret in `poshan-oidc` gives `invalid_client_credentials` and `/login?error` (401).
