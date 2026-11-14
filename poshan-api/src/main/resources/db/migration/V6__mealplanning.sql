-- Milestone 4, part 2: a person's weekly plan, built by hand (the AI comes later). A plan belongs to one person and
-- carries the family id of their membership, so it is tenant data. An entry is a published recipe in a slot on a day,
-- as written: no servings. Additive: the previous release ignores these tables.
CREATE SCHEMA mealplanning;

CREATE TABLE mealplanning.meal_plan (
    id              UUID        PRIMARY KEY,
    owner_user_id   UUID        NOT NULL REFERENCES identity.user_account (id),
    family_group_id UUID        NOT NULL REFERENCES family.family_group (id),
    -- Weeks start on Monday.
    week_start      DATE        NOT NULL CHECK (extract(isodow FROM week_start) = 1),
    created_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT meal_plan_owner_week_key UNIQUE (owner_user_id, week_start)
);
CREATE INDEX meal_plan_family ON mealplanning.meal_plan (family_group_id);

CREATE TABLE mealplanning.meal_plan_entry (
    id           UUID        PRIMARY KEY,
    meal_plan_id UUID        NOT NULL REFERENCES mealplanning.meal_plan (id),
    plan_date    DATE        NOT NULL,
    slot         TEXT        NOT NULL CHECK (slot IN ('BREAKFAST', 'LUNCH', 'DINNER', 'SNACK')),
    recipe_id    UUID        NOT NULL REFERENCES catalogue.recipe (id),
    created_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT meal_plan_entry_slot_key UNIQUE (meal_plan_id, plan_date, slot)
);
CREATE INDEX meal_plan_entry_recipe ON mealplanning.meal_plan_entry (recipe_id);
