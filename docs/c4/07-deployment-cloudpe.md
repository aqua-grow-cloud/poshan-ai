# C4 Deployment: shared cloudpe cluster (poshan.online)

```mermaid
C4Deployment
    title Poshan AI - Deployment on the shared cloudpe cluster

    Person(user, "User", "Browser")

    Deployment_Node(gh, "GitHub (aqua-grow-cloud)", "SaaS") {
        Container(appRepo, "poshan-ai", "Git repo + Actions", "Source. CI builds, scans, opens deployment pull requests")
        Container(ghcr, "GHCR", "Container registry", "ghcr.io/aqua-grow-cloud/poshan-*")
        Container(cfgRepo, "poshan-ai-config", "Git repo", "Kustomize base + overlays/cloudpe, CI-managed image tags")
        Container(platRepo, "aqua-grow-config", "Git repo", "Ingresses, Keycloak, CNPG clusters")
        Container(infraRepo, "aqua-grow-infrastructure", "Terraform", "Realm poshan, operators, DNS-independent secrets")
    }

    Deployment_Node(dns, "Registrar DNS", "poshan.online") {
        Container(records, "A records", "", "poshan.online, sso.poshan.online, app.poshan.online -> cluster IP")
    }

    Deployment_Node(cloud, "cloudpe cluster", "Kubernetes") {
        Deployment_Node(nsSys, "ingress-nginx, cert-manager, argocd", "") {
            Container(nginx, "ingress-nginx", "", "TLS termination, Let's Encrypt certificates")
            Container(argocd, "ArgoCD", "", "Apps poshan and poshan-ingresses; syncs main of the config repos")
        }
        Deployment_Node(nsPoshan, "namespace poshan", "") {
            Container(web, "poshan-web", "nginx", "Static SPA")
            Container(api, "poshan-api", "Spring Boot", "API and OIDC client (BFF)")
            ContainerDb(pg, "poshan-db", "CloudNativePG", "Database poshan")
        }
        Deployment_Node(nsKc, "namespace keycloak", "") {
            Container(kc, "Keycloak 26", "", "Shared with Aqua Grow. Realm poshan, frontend URL https://sso.poshan.online")
        }
    }

    Rel(user, records, "resolves")
    Rel(user, nginx, "app.poshan.online and sso.poshan.online", "HTTPS")
    Rel(nginx, web, "app.poshan.online /")
    Rel(nginx, api, "app.poshan.online /api /oauth2 /login /logout")
    Rel(nginx, kc, "sso.poshan.online /realms/poshan /resources only")
    Rel(api, kc, "token, JWKS, admin API", "http://keycloak.keycloak:8080, in-cluster")
    Rel(api, pg, "JDBC")
    Rel(appRepo, ghcr, "pushes images")
    Rel(appRepo, cfgRepo, "opens one pull request per environment (k3d-local, cloudpe)")
    Rel(argocd, cfgRepo, "pulls poshan/overlays/cloudpe", "SSH deploy key, read-only")
    Rel(argocd, platRepo, "pulls apps/ingress/poshan")
    Rel(api, ghcr, "image pulled from", "pull secret ghcr-pull")
    Rel(infraRepo, kc, "applies realm, clients, operators", "Terraform over port-forward")

    UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

Merging a deployment pull request in `poshan-ai-config` is the release approval; ArgoCD, which watches only `main`, rolls it out. The three hostnames are owned by the ArgoCD app `poshan-ingresses` in `aqua-grow-config` (`poshan.online` redirects to the app). The Keycloak ingress is deny by default: only the `poshan` realm and static assets are reachable from outside, the master realm and `/admin` are not. This Keycloak is shared with Aqua Grow and still has the hostname `sso.aqua-grow.cloud`; the realm attribute `frontendUrl` makes the `poshan` realm issue and serve everything as `https://sso.poshan.online`. The database and Keycloak are not part of this repo's overlay: they come from `aqua-grow-config` and `aqua-grow-infrastructure`.
