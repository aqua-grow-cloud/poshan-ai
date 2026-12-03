# SSO flow: operators, join links and the service account

```mermaid
sequenceDiagram
    autonumber
    actor O as Platform operator
    participant T as Terraform (stack keycloak-poshan)
    participant K as Keycloak (realm poshan)
    participant A as poshan-api
    actor F as Family member

    Note over O,K: Bootstrapping a platform operator (no email provider yet)
    O->>T: terraform apply (platform_operators, one-time password from the environment)
    T->>K: create user, temporary password, map role PLATFORM_OPERATOR
    O->>K: first sign-in (see the sign-in flow), Keycloak forces a new password
    K-->>A: ID token with realm role PLATFORM_OPERATOR (mapper realm-roles)
    A->>A: authorize platform endpoints by role

    Note over O,F: Join link (poshan ADR 0009): no self-registration, no email sent by the platform
    O->>A: create a join link for a family admin (admins create links for members)
    A-->>O: /join/<token> shown once (single use, 7 days; only its SHA-256 is stored)
    O-->>F: shares the link in any messaging app
    F->>A: open /join/<token> (public page of poshan-web)
    A-->>F: family name and link state, then the form (name, email, password, allergy declaration)
    F->>A: submit the form over HTTPS
    A->>K: client credentials grant, client poshan-admin
    K-->>A: service-account token (manage-users, view-users, scope kc-admin-api)
    A->>K: create the login via the Admin REST API (http://keycloak.keycloak:8080), password passes through once
    K-->>A: user id (or a password-policy message shown on the form)
    A->>A: one database transaction: account, consent, membership, audit event
    Note over A,K: If the transaction fails, the new Keycloak login is deleted again
    A-->>F: joined, continue with the sign-in flow
```

Two clients with different jobs, both Terraform-managed: `poshan-web` is the browser sign-in client (Authorization Code + PKCE, held by `poshan-api`), `poshan-admin` is a service account that can only manage and view users in this realm. Their secrets live in the namespace `poshan` (`poshan-oidc`, `poshan-admin`); neither is in git. The admin REST API is reached only inside the cluster: the public `sso.poshan.online` ingress does not route `/admin`.
