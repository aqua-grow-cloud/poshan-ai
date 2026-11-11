# C4 Level 3: Components of poshan-web

```mermaid
C4Component
    title poshan-web - Structure

    Container_Ext(api, "poshan-api", "Spring Boot", "REST API and login endpoints")

    Container_Boundary(web, "poshan-web (src/)") {
        Component(app, "app", "M1", "App shell, router, providers")
        Component(ui, "components", "M1", "Shared UI and layout (shadcn/ui, Tailwind)")
        Component(apiClient, "services/api", "M1", "Fetch wrapper: credentials, CSRF header, typed errors")

        Component(auth, "features/authentication", "M1", "Session context, login redirect, logout")
        Component(dashboard, "features/dashboard", "M1", "Signed-in landing page")
        Component(familyF, "features/family", "[planned M2]", "Family dashboard, members, invitations")
        Component(recipes, "features/recipes", "[planned M3]", "Browse and view recipes, operator review")

        Component(profileF, "features/profile", "[planned M4]", "Nutrition profile, sharing and consent")
        Component(planning, "features/meal-planning", "[planned M4, M5]", "Personal and household plans")
        Component(householdF, "features/household", "[planned M5]", "Household dashboard and members")
        Component(shopping, "features/shopping-list", "[planned M6]", "Household shopping lists, feedback")
    }

    Rel(app, auth, "wraps routes in session")
    Rel(app, dashboard, "routes to")
    Rel(auth, apiClient, "GET /api/v1/me, logout")
    Rel(dashboard, auth, "reads session")
    Rel(familyF, apiClient, "uses")
    Rel(recipes, apiClient, "uses")
    Rel(profileF, apiClient, "uses")
    Rel(planning, apiClient, "uses")
    Rel(householdF, apiClient, "uses")
    Rel(shopping, apiClient, "uses")
    Rel(apiClient, api, "HTTPS, session cookie + CSRF token")

    UpdateLayoutConfig($c4ShapeInRow="4", $c4BoundaryInRow="1")
```

Features never call `fetch` directly; all server communication goes through `services/api`, and server state lives in TanStack Query. The only React Context is the session in `features/authentication`. Features do not import from each other except to read the session; anything shared moves to `components`. Hiding something in the UI is never an access control: the API enforces every decision.

In M1 only the four components marked M1 plus the dashboard exist.
