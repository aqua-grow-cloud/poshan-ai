# C4 Level 3: Components of poshan-api

```mermaid
flowchart TB
    subgraph api["poshan-api (com.poshanai) - modules and allowed dependencies"]
        direction TB

        subgraph planning["Planning"]
            feedback["<b>feedback</b><br/>Meal ratings, pilot feedback<br/><i>planned M6</i>"]:::planned
            shoppinglist["<b>shoppinglist</b><br/>Household shopping lists<br/><i>planned M6</i>"]:::planned
            mealplanning["<b>mealplanning</b><br/>Personal and household plans<br/><i>M4, planned M5</i>"]:::built
        end

        subgraph personal["Personal data"]
            sharing["<b>sharing</b><br/>Revocable sharing grants<br/><i>planned M5</i>"]:::planned
            profile["<b>profile</b><br/>Private food preferences<br/><i>M4</i>"]:::built
        end

        subgraph content["Recipes and nutrition"]
            ai["<b>ai</b><br/>Plan suggester: Ollama, Claude, fake, off<br/><i>M4</i>"]:::built
            nutrition["<b>nutrition</b><br/>Pure calculation, no database<br/><i>M3</i>"]:::built
            catalogue["<b>catalogue</b><br/>Ingredients, recipes, review<br/><i>M3</i>"]:::built
        end

        subgraph tenancy["Families"]
            household["<b>household</b><br/>Households, memberships<br/><i>planned M5</i>"]:::planned
            family["<b>family</b><br/>Family groups, members, join links<br/><i>M2</i>"]:::built
        end

        subgraph commercial["Commercial service, off by default (ADR 0014)"]
            notification["<b>notification</b><br/>Messages to people<br/><i>stage 1</i>"]:::built
            fulfilment["<b>fulfilment</b><br/>Kitchens, packing, delivery, recall<br/><i>stage 4, 5</i>"]:::built
            ordering["<b>ordering</b><br/>Subscriptions, weeks, meals<br/><i>stage 3</i>"]:::built
            offering["<b>offering</b><br/>Recipe versions, meals, plans<br/><i>stage 2</i>"]:::built
            payment["<b>payment</b><br/>Charges, refunds, partner pay<br/><i>stage 3, 5</i>"]:::built
            customer["<b>customer</b><br/>Addresses, dietary profile<br/><i>stage 1, 2</i>"]:::built
            partner["<b>partner</b><br/>Partner organisations, members, documents<br/><i>stage 0, 1</i>"]:::built
            servicearea["<b>servicearea</b><br/>Areas, postcodes, weekly clock<br/><i>stage 1</i>"]:::built
            market["<b>market</b><br/>Countries we sell in<br/><i>ADR 0015</i>"]:::built
            settings["<b>settings</b><br/>Business parameters<br/><i>stage 1</i>"]:::built
            administration["<b>administration</b><br/>Staff permissions, audit search<br/><i>stage 1</i>"]:::built
        end

        subgraph foundation["Foundation"]
            identity["<b>identity</b><br/>Current user, account mapping<br/><i>M1, extended M2</i>"]:::built
            audit["<b>audit</b><br/>Append-only sensitive-operation log<br/><i>M2</i>"]:::built
            platform["<b>platform</b><br/>Security, errors, saved events, jobs<br/><i>M1</i>"]:::built
        end
    end

    feedback -->|rated entries| mealplanning
    shoppinglist -->|planned recipes| mealplanning
    shoppinglist -->|access checks| household

    mealplanning -->|grant checks| sharing
    mealplanning -->|preferences, exclusions| profile
    mealplanning -->|selection, adaptation| ai
    mealplanning -->|totals| nutrition
    mealplanning -->|recipes| catalogue
    mealplanning -->|participants| household

    sharing -->|granted scopes| profile
    profile -->|excluded ingredient IDs| catalogue
    profile -->|owner lookup| identity
    catalogue -->|totals| nutrition
    catalogue -->|operator check| identity

    household -->|family membership| family
    mealplanning -->|owner's family| family
    mealplanning -->|caller| identity
    family -->|resolves users| identity
    notification --> fulfilment & ordering & offering & payment & partner & servicearea & market & identity
    fulfilment --> ordering & offering & payment & customer & partner & catalogue & servicearea & settings & identity
    ordering --> offering & payment & customer & partner & servicearea & market & settings & identity
    offering --> customer & partner & catalogue & nutrition & servicearea & market & settings & identity
    payment --> partner & market & identity
    customer --> catalogue & servicearea & market & identity
    partner --> servicearea & market & settings & identity
    servicearea --> market & settings & identity
    settings --> market & identity
    identity --> market
    administration --> identity
    identity -.->|records| audit

    sharing -.->|records| audit
    profile -.->|records| audit
    family -.->|records| audit
    partner & administration & settings & servicearea & customer & offering & payment & ordering & fulfilment -.->|records| audit
    catalogue -.->|records| audit
    mealplanning -.->|records| audit

    classDef built stroke-width:3px
    classDef planned stroke-dasharray:6 4
```

Solid border: exists. Dashed border: arrives in the milestone shown. Solid arrow: allowed compile-time dependency. Dotted arrow: writes audit records.

Each component is one top-level package and one Postgres schema. Only the arrows drawn here are allowed; the Spring Modulith `ModularityTests` fails the build on any other cross-module dependency. Dependencies only point downwards through the layers, so there are no cycles. Rules that are not drawn to keep the diagram readable:

- Every module may use `platform`, and any module performing a sensitive operation may write to `audit`.
- Only `mealplanning` and `sharing` may read from `profile`. `ai` never sees a profile; it receives derived constraints from `mealplanning`.
- `nutrition` depends on nothing: `catalogue` gathers the grams and per-100 g values and asks it for totals, so nutrition stays a pure calculation. `nutrition` and `ai` have no dependency on each other: nutrition values never come from the LLM.
- The commercial modules exist in every build, but their endpoints and timed jobs only where `poshan.commercial.enabled` is on ([ADR 0014](../adr/0014-commercial-service.md)). No pilot module may depend on them.
- `notification` listens to events; nothing depends on it. `payment` knows nothing about meals: whoever owes or gets money is named by a reference.
- `fulfilment` changes orders only through `ordering.MealProgressService`.
- Kitchens never get a customer's address or phone. Only the driver of a run gets them, from acceptance until some hours after the delivery.
- Modules reference each other's data by ID through published interfaces, never through JPA entities.

This diagram is a Mermaid flowchart rather than a Mermaid C4 diagram because the C4 renderer cannot route this many relationships legibly.
