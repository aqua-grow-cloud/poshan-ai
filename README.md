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

| Service | URL |
|---|---|
| Web app | http://localhost:5173 |
| API health | http://localhost:8080/actuator/health |
| Keycloak | http://localhost:8081 |
| Captured email | http://localhost:8025 |

## Checks

```sh
make test       # API: format, unit, integration, module boundaries. Web: lint, types, tests, build
make e2e        # browser tests against the running development stack
make docs       # C4 diagrams render
make images     # build the three container images
```

`make help` lists everything.

## How a change reaches the cluster

A merge to `main` runs CI. When every job is green, CI builds and scans three images, pushes them to
GHCR tagged with the commit, and opens a pull request with those tags in `poshan-ai-config`. Merging that pull request approves the deployment. ArgoCD in the cluster
watches that repository and rolls the change out. Nothing is deployed by hand.

## Notes for this machine

The global npm configuration points at a private registry. `.npmrc` files in this repository, in
`poshan-web/` and in `e2e/` select the public registry for this project only.
