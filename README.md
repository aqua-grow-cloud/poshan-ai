# Poshan AI

Eat Better. Live Healthier. A family nutrition and meal-planning platform, in pilot.

This repository holds the application. Deployment configuration lives in the separate
`poshan-ai-config` repository.

| Path | What it is |
|---|---|
| `poshan-api/` | Spring Boot 4 (Java 21) modular monolith: REST API, authorization, login handling |
| `poshan-web/` | React + TypeScript single-page app |
| `keycloak/` | Keycloak realm as code, built into the `poshan-keycloak-config` image |
| `e2e/` | Playwright browser tests |
| `docs/` | Product brief, decisions (`adr/`), data model, C4 diagrams (`c4/`) |

Start with [`docs/product-brief.md`](docs/product-brief.md) and [`docs/architecture.md`](docs/architecture.md).

## Prerequisites

Docker Desktop (running), JDK 21, Node 24, GNU Make. For browser tests locally: Google Chrome.

## Run it locally

```sh
make dev-up     # Postgres, Keycloak with the poshan realm, Mailpit
make api-run    # terminal 2: API on http://localhost:8080
make web-run    # terminal 3: web app on http://localhost:5173
```

Open http://localhost:5173 and sign in with one of the development users defined in
`keycloak/dev/dev-users.yaml`. They exist only in development stacks.

Development runs the **commercial service** ([ADR 0014](docs/adr/0014-commercial-service.md)): the start page is its public
home page. `make sample-data` adds sample plans and meals in Germany (postcode 70173) and in
India (PIN code 534406); India is open to customers in development only. For the family pilot, start the API with
`POSHAN_COMMERCIAL_ENABLED=false make api-run`.

| Service | URL |
|---|---|
| Web app | http://localhost:5173 |
| API health | http://localhost:8080/actuator/health |
| Keycloak | http://localhost:8081 |
| Captured email | http://localhost:8025 |

## Checks

```sh
make test       # API: format, unit, integration, module boundaries. Web: lint, types, tests, build
make e2e        # browser tests of both services against the running development stack (stop your own API first)
make docs       # C4 diagrams render
make images     # build the three container images
```

`make help` lists everything.

## How a change reaches the cluster

Pull requests are squash-merged and their **title** (a Conventional Commit such as
`feat(family): invite members by email`) decides the next version. See
[`.claude/skills/versioning/SKILL.md`](.claude/skills/versioning/SKILL.md) and
[ADR 0008](docs/adr/0008-semantic-versioning.md).

1. A merge to `main` runs prepare, build and tests. release-please then opens or refreshes one pull
   request, "chore(main): release X.Y.Z", with the version and changelog.
2. Merging the release pull request cuts the release: CI tags `vX.Y.Z`, builds and scans the three
   images, pushes them to GHCR as `X.Y.Z`, and opens a deploy pull request in `poshan-ai-config`.
3. Merging the deploy pull request approves the deployment. ArgoCD in the cluster watches that
   repository and rolls the version out. Nothing is deployed by hand.

## Notes for this machine

The global npm configuration points at a private registry. `.npmrc` files in this repository, in
`poshan-web/` and in `e2e/` select the public registry for this project only.
