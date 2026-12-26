# ADR 0014: The commercial service shares the pilot's code

Status: accepted (2026-12-25)

## Context

The product requirements for "Eat Better and Live Healthier" describe a paid service: customers subscribe to a
meal plan, partner kitchens cook it and partner companies deliver it. That contradicts several decisions made for
the family pilot (closed, free, English, no mail). The owner chose to reuse this code instead of starting again.

## Decision

Decided by the owner:

- **Reuse.** The commercial service is built as new modules in this repository, with the pilot's sign-in, audit log,
  catalogue, nutrition engine and release process.
- **The platform is the seller.** It sets the prices and pays the partners.

Decided for the implementation:

- **One switch, off by default.** `poshan.commercial.enabled` (`POSHAN_COMMERCIAL_ENABLED`). Controllers and timed
  jobs of the commercial service carry `@ConditionalOnCommercial`; with the switch off their addresses answer 404
  and no scheduler starts. Its tables exist in every database, empty in the pilot, so there is one migration history.
- **The existing installation, as a Beta** (owner, 2026-12-26; replaces "its own deployment"). app.poshan.online is a
  proof of concept without customers, so the commercial service is switched on there instead of in a second
  installation. While payments are only pretended, every page says that it is a Beta. The family screens are not shown
  there any more; their data stays. Decide again about a separate installation before the first real customer.
- **An organisation is a tenant** (module `partner`), as a family is in the pilot: a nutritionist, a kitchen or a
  delivery company. A person can work for several, so the organisation id comes from the request, and counts only
  after `OrganisationAccessService.requireMember` has matched it with the caller's own membership. Another tenant's
  id answers 404, like one that does not exist. The platform operator sets organisations up and is not a member.
- **Events are saved with the change that caused them** (Spring Modulith's JDBC event publication registry, table
  `platform.event_publication`) and removed once the listener has finished. A listener that failed or was cut off by a
  crash gets the event again, without a limit on attempts. Events carry ids only. A listener may see an event twice
  and must be safe to repeat.
- **Timed work runs once per key** (`JobRunner`, table `platform.job_run`): the work and the record that it ran are
  one transaction. This covers database changes only; work that must reach another system publishes an event.

## What this changes in earlier decisions

For the commercial service only. In the family pilot they all stand.

| Decision | In the pilot | In the commercial service |
|---|---|---|
| [ADR 0001](0001-pilot-shape.md) | Closed, invited families; the family is the tenant; English only | Customers sign up themselves; partner organisations are tenants; more than one language is allowed |
| [ADR 0005](0005-pilot-scope-cuts.md) items 1 and 10 | No billing, no translation | Both are in scope |
| [ADR 0009](0009-join-links.md) | No mail; join links | Mail is sent, so an email address can be verified |
| [ADR 0010](0010-food-preferences-and-calories.md) | Calories from the macros, fibre not counted separately | Open: food that is sold needs a legally checked calculation before launch |

Unchanged: adults only, no onboarding of people with food allergies, and no unsupported health claims.

More than one country: see [ADR 0015](0015-markets.md).

## Alternatives considered

- **A new repository:** a clean start, but sign-in, audit, catalogue, nutrition and the release pipeline would be built
  and maintained twice.
- **One installation for both:** fewer things to run, but the pilot's private data and paying customers' data would
  share a database and a login. Chosen for the Beta, where there are no customers yet.
- **A message broker** (Kafka, RabbitMQ) for events, or a job library (Quartz, JobRunr): each is another system to
  run or a larger dependency. Postgres already gives the guarantees that are needed now.

## Consequences

- Every endpoint of an organisation has a test with another organisation's id.
- A change to shared code can affect both services, so both the switched-on and switched-off application are tested.
- `audit_event` has a `family_group_id` but no organisation column; until one is added the organisation id is in the
  event's metadata.
- The event table's columns belong to the library: a Spring Modulith upgrade can need a migration.
- An event whose listener can never succeed is retried every minute until somebody fixes the cause; watching for such
  events is part of the readiness work before launch.
- Partner organisations can so far be set up only by the operator, for people who already have an account.
