# C4 Level 3: Components of poshan-web

```mermaid
C4Component
    title poshan-web - Structure

    Container_Ext(api, "poshan-api", "Spring Boot", "REST API and login endpoints")

    Container_Boundary(web, "poshan-web (src/)") {
        Component(app, "app", "M1", "App shell, router, providers")
        Component(ui, "components", "M1", "Shared UI and layout (shadcn/ui, Tailwind)")
        Component(apiClient, "services/api", "M1, M2", "Fetch wrapper: credentials, CSRF header, typed errors; types generated from openapi.json")

        Component(auth, "features/authentication", "M1", "Session context, login redirect, logout")
        Component(dashboard, "features/dashboard", "M1", "Signed-in landing page")
        Component(joinF, "features/join", "M2", "Public join page: link state, sign-up form")
        Component(familyF, "features/family", "M2", "Family admin: members and join links")
        Component(operatorF, "features/operator", "M2", "Operator: families and admin join links")
        Component(customer, "features/customer", "Commercial", "Public pages, sign-up, ordering, my week and managing the subscription (ADR 0014)")
        Component(work, "features/work", "Commercial", "Work areas: where a person works, invitations, platform staff and their permissions")
        Component(partner, "features/partner", "Commercial", "Partners apply, upload papers, set up kitchens, delivery times and colleagues; staff check them")
        Component(offer, "features/offer", "Commercial", "Staff look after areas, content review, meals and prices, partner rates and settings")
        Component(kitchen, "features/kitchen", "Commercial", "Kitchens answer proposals, cook, shop, pack boxes, print labels and hand over")
        Component(delivery, "features/delivery", "Commercial", "Delivery companies answer offers and drive runs; proof is kept on the phone without a connection")
        Component(runPlanning, "features/planning", "Commercial", "Staff assign meals to kitchens and runs to delivery companies")
        Component(control, "features/control", "Commercial", "Staff handle urgent cases, complaints, refunds, cancellations, partner pay and recalls, and see daily figures and the audit log")
        Component(service, "components/service", "Commercial", "Asks the API which service this installation is and picks the screens")
        Component(recipes, "features/recipes", "[planned M3]", "Browse and view recipes, operator review")

        Component(profileF, "features/profile", "[planned M4]", "Nutrition profile, sharing and consent")
        Component(planning, "features/meal-planning", "[planned M4, M5]", "Personal and household plans")
        Component(householdF, "features/household", "[planned M5]", "Household dashboard and members")
        Component(shopping, "features/shopping-list", "[planned M6]", "Household shopping lists, feedback")
    }

    Rel(app, auth, "wraps routes in session")
    Rel(app, dashboard, "routes to")
    Rel(app, joinF, "routes to, public")
    Rel(app, service, "asks which screens exist")
    Rel(app, customer, "routes to, commercial service only")
    Rel(app, work, "routes to, commercial service only")
    Rel(work, auth, "reads session")
    Rel(work, apiClient, "uses")
    Rel(app, partner, "routes to, commercial service only")
    Rel(partner, auth, "reads session")
    Rel(partner, apiClient, "uses")
    Rel(app, offer, "routes to, commercial service only")
    Rel(offer, apiClient, "uses")
    Rel(app, kitchen, "routes to, commercial service only")
    Rel(kitchen, apiClient, "uses")
    Rel(app, delivery, "routes to, commercial service only")
    Rel(delivery, apiClient, "uses")
    Rel(app, runPlanning, "routes to, commercial service only")
    Rel(runPlanning, apiClient, "uses")
    Rel(app, control, "routes to, commercial service only")
    Rel(control, apiClient, "uses")
    Rel(delivery, auth, "reads session")
    Rel(service, apiClient, "GET /api/v1/version")
    Rel(customer, auth, "reads session")
    Rel(app, familyF, "routes to")
    Rel(app, operatorF, "routes to")
    Rel(auth, apiClient, "GET /api/v1/me, logout")
    Rel(dashboard, auth, "reads session")
    Rel(joinF, apiClient, "uses (no session needed)")
    Rel(familyF, apiClient, "uses")
    Rel(operatorF, apiClient, "uses")
    Rel(recipes, apiClient, "uses")
    Rel(profileF, apiClient, "uses")
    Rel(planning, apiClient, "uses")
    Rel(householdF, apiClient, "uses")
    Rel(shopping, apiClient, "uses")
    Rel(apiClient, api, "HTTPS, session cookie + CSRF token")

    UpdateLayoutConfig($c4ShapeInRow="4", $c4BoundaryInRow="1")
```

Features never call `fetch` directly; all server communication goes through `services/api`, and server state lives in TanStack Query. The only React Context is the session in `features/authentication`. Features do not import from each other except to read the session; anything shared moves to `components`. Hiding something in the UI is never an access control: the API enforces every decision.

Components marked M1 or M2 exist; the others are planned. In the family pilot `features/join` is the only screen that works without a session: the join link is its credential. Where the commercial service is switched on, the home page, Discover, signing up, the legal pages and cancelling a contract are public too. `ServiceGate` chooses between the two sets of screens; in the family pilot the customer addresses show "Page not found". It also loads the markets, so that `components/market/useFormats` can write every amount and time as its market does (ADR 0015). All words of the customer screens are in `features/customer/text.ts`, and those of the work areas in the `text.ts` of each feature and in `components/work/words.ts`, so another language can be added. After signing in, `app/CommercialStart` takes platform staff and partners to their work area and customers to their week. `poshan-web/openapi.json` is checked against the running API by `OpenApiDocumentIT`, and `npm run api:types` turns it into `src/services/api/schema.d.ts` (CI fails if that file is stale), so the web app's types cannot drift from the API.
