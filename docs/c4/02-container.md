# C4 Level 2: Containers

```mermaid
C4Container
    title Poshan AI - Containers

    Person(user, "User", "Family member, admin or platform operator, in a browser")
    Person(operator, "Platform Operator", "Runs the knowledge-base pipeline locally")

    System_Boundary(poshan, "Poshan AI") {
        Container(web, "poshan-web", "React, TypeScript, Vite, nginx", "Single-page app. Holds no tokens")
        Container(api, "poshan-api", "Java 21, Spring Boot modular monolith", "REST API, authorization, nutrition engine. Also the OIDC client (BFF)")
        Container(keycloak, "Keycloak", "Keycloak, realm poshan", "Authentication and identity. Self-registration off")
        ContainerDb(db, "PostgreSQL", "CloudNativePG", "Database poshan (app data, sessions) and database keycloak")
        Container(mailpit, "Mailpit", "SMTP capture", "Catches all mail until a real provider is chosen")
    }

    Container(kb, "kb-pipeline", "Python, [planned M0.5]", "Video transcript to draft recipe JSON")
    System_Ext(llm, "Claude (EU endpoint)", "[planned M4]")

    Rel(user, web, "Loads the app", "HTTPS")
    Rel(user, api, "Calls /api/v1, login and logout", "HTTPS, session cookie + CSRF token")
    Rel(user, keycloak, "Signs in", "OIDC redirect")
    Rel(api, keycloak, "Exchanges code, fetches keys", "OIDC token and JWKS")
    Rel(api, db, "Reads and writes", "JDBC, Flyway migrations")
    Rel(keycloak, db, "Stores realm data", "JDBC")
    Rel(keycloak, mailpit, "Account email", "SMTP")
    Rel(api, mailpit, "Invitation email [planned M2]", "SMTP")
    Rel(api, llm, "Recipe IDs and derived constraints only", "HTTPS")
    Rel(operator, kb, "Runs and corrects")
    Rel(kb, api, "Imports draft records for review [planned M3]", "HTTPS")

    UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

The browser talks to one origin: an ingress routes `/api`, `/oauth2`, `/login`, `/logout` and `/actuator/health` to `poshan-api` and everything else to `poshan-web`. `poshan-api` performs the Authorization Code + PKCE flow with Keycloak and keeps tokens server-side in a Postgres-backed session, so the browser only ever holds an `HttpOnly` cookie. The API also accepts bearer JWTs for tests and future clients. `kb-pipeline` is a separate tool outside the deployed system.
