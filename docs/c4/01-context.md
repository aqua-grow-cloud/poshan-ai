# C4 Level 1: System Context

```mermaid
C4Context
    title Poshan AI - System Context

    Person(member, "Family Member", "Adult who keeps a private nutrition profile and plans meals")
    Person(familyAdmin, "Family Admin", "Manages membership of one family group")
    Person(householdAdmin, "Household Admin", "Manages one household and its shared plans")
    Person(operator, "Platform Operator", "The owner. Onboards families, reviews and publishes recipes")

    System(poshan, "Poshan AI", "Family nutrition and meal-planning platform")
    System(kb, "Knowledge-base pipeline", "[planned M0.5] Offline tool that turns the owner's cooking videos into draft recipes")

    System_Ext(llm, "Claude (EU endpoint)", "[planned M4] Selects and adapts catalogue recipes by ID")
    System_Ext(mail, "Email provider", "[planned M7] Invitations and account mail. Mailpit until then")
    System_Ext(github, "GitHub", "Source, CI, container registry, GitOps config")

    Rel(member, poshan, "Plans meals, manages own profile and sharing")
    Rel(familyAdmin, poshan, "Invites and removes family members")
    Rel(householdAdmin, poshan, "Manages household, shared plans, shopping lists")
    Rel(operator, poshan, "Creates family groups, publishes recipes, reads feedback")
    Rel(operator, kb, "Runs extraction, corrects drafts")
    Rel(kb, poshan, "Delivers draft recipes and ingredients for review")
    Rel(poshan, llm, "Sends derived constraints only, never identity or body data")
    Rel(poshan, mail, "Sends invitation and account email")
    Rel(github, poshan, "Builds and deploys")

    UpdateLayoutConfig($c4ShapeInRow="4", $c4BoundaryInRow="1")
```

Poshan AI serves ten isolated family groups during the pilot. All four roles are adults with their own login; there is no public sign-up, so every family enters through the platform operator. Recipes originate only from the operator's knowledge base. The LLM never receives names, weight or date of birth, and never produces nutrition values. Elements tagged `[planned Mx]` do not exist until that milestone.
