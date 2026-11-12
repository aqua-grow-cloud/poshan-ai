# C4 Deployment: local k3d environment

```mermaid
C4Deployment
    title Poshan AI - Deployment on k3d (family 1 and development)

    Deployment_Node(gh, "GitHub", "SaaS") {
        Container(appRepo, "poshan-ai", "Git repo + Actions", "Source. CI tests, builds, scans")
        Container(ghcr, "GHCR", "Container registry", "poshan-api, poshan-web, poshan-keycloak-config")
        Container(cfgRepo, "poshan-ai-config", "Git repo", "Helm charts, ArgoCD apps, image tags per environment")
    }

    Deployment_Node(mac, "Owner's machine", "macOS, Docker Desktop") {
        Deployment_Node(k3d, "k3d cluster", "k3s in Docker") {
            Deployment_Node(nsSys, "system namespaces", "") {
                Container(traefik, "Traefik ingress", "", "poshan.localhost and auth.poshan.localhost")
                Container(argocd, "ArgoCD", "", "Syncs the cluster from poshan-ai-config")
                Container(cnpg, "CloudNativePG operator", "", "Manages Postgres and backups")
            }
            Deployment_Node(nsApp, "namespace poshan", "") {
                Container(web, "poshan-web", "nginx", "Static SPA")
                Container(api, "poshan-api", "Spring Boot", "API and BFF")
                Container(kc, "Keycloak", "", "Realm applied by config Job")
                ContainerDb(pg, "Postgres cluster", "CloudNativePG", "poshan and keycloak databases")
                Container(mailpit, "Mailpit", "", "Mail capture")
            }
        }
    }

    Rel(appRepo, ghcr, "pushes images tagged with commit SHA")
    Rel(appRepo, cfgRepo, "CI opens a pull request with the released version")
    Rel(argocd, cfgRepo, "pulls desired state", "SSH deploy key, read-only")
    Rel(api, ghcr, "image pulled from", "pull secret")
    Rel(web, ghcr, "image pulled from", "pull secret")
    Rel(traefik, web, "/")
    Rel(traefik, api, "/api, /oauth2, /login, /logout")
    Rel(traefik, kc, "auth.poshan.localhost")
    Rel(api, pg, "JDBC")
    Rel(kc, pg, "JDBC")
    Rel(cnpg, pg, "manages")

    UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

The cluster is created by `make bootstrap` in the config repo and from then on changes only through git. Merging a release pull request in `poshan-ai` builds the images, and CI opens a pull request with the version in `poshan-ai-config`; once a person merges it, ArgoCD, which watches only that repo, pulls the change. Nothing reaches into the cluster from outside, so it works behind a home router. Rollback is a `git revert` in the config repo. Before a second family joins (M7), the same charts are deployed to a single-node k3s VM in the EU with a new `envs/prod-vm/` values file.
