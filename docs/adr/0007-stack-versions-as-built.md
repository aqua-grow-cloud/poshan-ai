# ADR 0007: Stack versions as built in milestone 1

Status: accepted (2026-11-11)

The original brief named Spring Boot 3.x and ESLint. Milestone 1 was built on what was current and
supported on the day:

| Area | Brief | Built | Why |
|---|---|---|---|
| Backend framework | Spring Boot 3.x | Spring Boot 4.1.2 (Spring Security 7, Spring Modulith 2.1) on Java 21 | 3.x is no longer offered by Spring Initializr and is outside free security support. Chosen by the owner. |
| Lint | ESLint | oxlint, with `typescript/no-explicit-any` as an error and warnings failing the build | It is what the current Vite React template ships; the rule the brief cared about is enforced. |
| Forms | React Hook Form | Not installed yet | Milestone 1 has no form. It is added with the first one (M2 invitations). |
| Secrets in git | SOPS | Not used yet | No secret needs to live in git until the LLM API key (M4). Bootstrap generates secrets in the cluster. |
| Backups | Scheduled backup to a local volume | Not configured | CloudNativePG backs up to object storage or volume snapshots; neither exists on k3d. Moved to M7 with the EU server. |
| Health through ingress | `/actuator/health` routed publicly | Not routed | Probes reach it inside the cluster; there is no reason to expose it. |
| Keycloak test library | testcontainers-keycloak | Plain Testcontainers `GenericContainer` | Avoids a third-party dependency whose compatibility with Testcontainers 2 was unverified. |

Other versions: React 19, Vite 8, TypeScript 7, Tailwind 4, TanStack Query 5, Zod 4, React Router 8,
Vitest 5, MSW 3, Playwright; Keycloak 26.8, PostgreSQL 17, ArgoCD chart 10.17, CloudNativePG chart 0.29.
