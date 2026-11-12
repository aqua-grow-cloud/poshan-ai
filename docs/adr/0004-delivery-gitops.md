# ADR 0004: GitHub, k3d and ArgoCD with a separate config repository

Status: accepted (2026-11-11)

## Decision

- Two private GitHub repositories: `poshan-ai` (application source) and `poshan-ai-config` (Helm charts, ArgoCD applications, per-environment values).
- GitHub Actions tests, scans and builds images to GHCR, then requests deployment by opening a pull request with the new image tags in the config repository; a person approves by merging it (changed from an automatic commit on 2026-11-11). ArgoCD watches only the config repository. Rollback is a `git revert` there.
- The deployed environment is a local k3d cluster created by `make bootstrap`. Docker Compose runs only Postgres, Keycloak and Mailpit for the inner development loop.
- Keycloak realm configuration is code (`keycloak-config-cli`), built into an image so Compose and the cluster apply the same definition.
- Postgres runs under the CloudNativePG operator.
- Secrets are generated into the cluster by the bootstrap. SOPS is introduced when the first secret must live in git (the LLM API key, M4).
- Before family 2, the same charts are deployed to a single-node k3s server in the EU.

## Consequences

- No manual `kubectl apply` and no clicking in the Keycloak console.
- One-time owner actions: create the two repositories and add two deploy keys.
- Kubernetes is used earlier than the product strictly needs; accepted because the owner wants the full delivery loop from the first milestone.

Update 2026-11-12: images are tagged with the release version and built only when a release is cut; see ADR 0008.
