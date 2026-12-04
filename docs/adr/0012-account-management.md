# ADR 0012: Account management: profile, family and food preferences

Status: accepted (2026-12-04)

## Decision

Decided by the owner while planning the account area. It adds to [ADR 0009](0009-join-links.md) (how people join) and
[ADR 0010](0010-food-preferences-and-calories.md) (what the profile holds) and changes neither.

One **Account** area at `/account` with three tabs. The old `/family` and `/profile` routes redirect to it.

| Tab | Route | What it holds |
|---|---|---|
| Profile | `/account` | Name (editable), email (read-only), the no-allergy declaration and its date, the family and the person's role |
| Family | `/account/family` | The family name and members; for an admin also roles, rename and join links |
| Food preferences | `/account/food` | Diet, cuisines, excluded ingredients and maximum cooking time (ADR 0010), with "Reset to defaults" |

### Profile

- **The name is changed in Keycloak first, then in the application.** `PATCH /api/v1/me` takes a first and a last
  name, writes them to the login through the `poshan-admin` service account, and only then updates the account
  and writes the audit event `ACCOUNT_NAME_CHANGED`. No database transaction is open during the Keycloak call.
  Keycloak's user profile validates the whole user, so the user is read and written back whole.
- **The email is read-only during the pilot.** It is the login (ADR 0009: `username` is the email), `verifyEmail`
  is off and the platform sends no mail, so a change could not be confirmed.
- **No password change in the app.** Not required for the pilot; nothing in `poshan-api` handles a password after
  the join step (ADR 0009).

### Family

- **A member leaves only by being removed by an admin or the operator.** There is no "leave" action. An admin cannot
  remove themselves; another admin demotes and then removes them, or the operator removes them. A family always keeps at least one admin, so the
  last admin can neither be removed nor demoted (409).
- **Admins promote and demote.** `PUT /api/v1/family/members/{userId}/role`, admin only; audit event
  `MEMBER_ROLE_CHANGED` carries the new role.
- **Admins rename the family.** `PATCH /api/v1/family`, name only, audit event `FAMILY_RENAMED`. The description
  is set when the operator creates the family and has no edit endpoint.
- The family is always the caller's own, taken from their membership; no URL carries a family id. Admins see names
  and roles only, never contact details (unchanged).

### Food preferences

- No backend change. "Reset to defaults" puts the form back to any diet, no limit, no cuisines and nothing
  excluded, and sends nothing: the person still presses Save.

## Consequences

- A signed-in browser session keeps the name from the token it was created with, so it shows the new name only
  after the next sign-in. The Account page and the family list read the application account and show it at once.
  A request that authenticates with an older bearer token would put the old name back. The browser flow never does.
- If the Keycloak call succeeds and the database step fails, Keycloak has the new name and the account catches up
  at the next sign-in.
- An admin who must leave is removed by the operator (`DELETE /api/v1/operator/families/{familyId}/members/{userId}`,
  audited with the operator as actor) or by another admin after demoting them. The last admin is protected in both
  cases: to replace a lone admin, the operator makes a join link for a new admin first and removes the old one after
  the new one has joined.
- Self-removal that is refused is a behaviour change for any client of `DELETE /api/v1/family/members/{userId}`.
  Only the web app uses it and it never offered the action.

## Alternatives considered

- **Email change through Keycloak's account console:** needs mail or an unverified change; deferred.
- **Password change:** a link to Keycloak's account console would work, but it was not asked for.
- **A leave action for members:** in a closed pilot the admin manages membership; a member who leaves would also
  be left without a family and a join link to get back.
- **Resetting preferences with an immediate save:** a mis-click would lose a person's choices at once.
