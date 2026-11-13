# 0009: Joining a family with a join link

Status: accepted (2026-11-13)

## Context

The pilot is closed (ADR 0001): the operator creates each family and its admin, and admins add their own
members. Keycloak self-registration is off. The platform sends no email. A new person therefore needs a way
to get a login that does not depend on a mail system or on a public sign-up page.

## Decision

- **Join links.** The operator creates a link for a family's admin; admins create links for members. The
  link is `/join/<token>`: 256 random bits, single use, valid 7 days, fixing the role. Only the SHA-256 of
  the token is stored; the URL is shown once, when created or renewed. A lost or expired link is renewed
  (new secret, old link dead) or revoked. The admin shares the link by any messaging app. The link is not
  tied to an email address: whoever holds it joins, once.
- **A public page creates the login.** The join page (a route in `poshan-web`, no separate app) shows the
  family name and the link's state (valid, expired, used, revoked, not valid) and, for a valid link, a form:
  first name, last name, email, password and the "no food allergies" declaration. `poshan-api` creates the
  Keycloak login through the `poshan-admin` service account, then the account, consent, membership and
  audit event in one database transaction. If that transaction fails, the new login is deleted again; no
  network call happens inside a database transaction.
- **Credentials.** The password passes through `poshan-api` once, straight to Keycloak. It is never stored,
  logged, audited or echoed, and no request or command object prints it. The deployment must serve the
  public page over HTTPS. Keycloak enforces the password policy (at least 8 characters) and its message is
  shown on the form.
- **Realm changes** (as code): the `poshan-admin` client with `manage-users` and `view-users`, **and** the
  built-in `kc-admin-api` client scope (Keycloak 26.8 refuses Admin API tokens without it); `verifyEmail` is
  off, because no mail is sent; `passwordPolicy` is `length(8)`. Registration stays off.
- **Names.** Keycloak's user profile requires a first and a last name; a user without a last name cannot
  sign in ("Account is not fully set up"), so the form asks for both.

## Alternatives considered

- Keycloak emailing a set-password link (`execute-actions-email`): works, but means mail in every
  environment and generic wording that cannot name the family.
- Social login: needs provider registrations and secrets per environment, and Google rejects
  `*.localhost` redirect URIs, so it would not work in the local cluster.
- Opening Keycloak registration: reopens the "no public sign-up" decision.
- A separate join web app: a new deployable that would still call the same API, so no isolation gained.

## Consequences

- The public endpoints `POST /api/v1/join/preview` and `POST /api/v1/join` need no session and no CSRF
  token. They are not rate limited in the pilot: a token cannot be guessed (256 bits) and a link works
  once. Add rate limiting before family 2 (Milestone 7).
- Whoever holds a link can join; a leaked link is dealt with by revoking it. A member list shows who
  joined.
- The email entered on the form is not verified; it identifies the login but proves nothing about the
  mailbox.
- A taken email answers "an account with this email already exists", which reveals that the email is
  registered. Accepted for the pilot.
- New secret `POSHAN_ADMIN_CLIENT_SECRET`. An existing cluster needs `make bootstrap` once before the
  release that introduces this (see the `poshan-ai-config` runbook); this makes that release breaking by
  the versioning checklist.
