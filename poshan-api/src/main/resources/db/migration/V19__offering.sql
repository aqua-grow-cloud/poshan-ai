-- Commercial service, stage 2: what can be sold. Recipe versions with their rights, meals with a price, weekly plans,
-- and the customer's dietary wishes. Beside the pilot's catalogue: catalogue recipes are not for sale and stay as they
-- are. Additive: the previous release ignores these tables.
CREATE SCHEMA offering;

-- What a household measure of an ingredient weighs. Grams need no row.
CREATE TABLE offering.ingredient_unit (
    ingredient_id UUID           NOT NULL REFERENCES catalogue.ingredient (id),
    unit          TEXT           NOT NULL CHECK (unit IN ('MILLILITRE', 'PIECE', 'CUP', 'TABLESPOON', 'TEASPOON')),
    grams         NUMERIC(10, 3) NOT NULL CHECK (grams > 0),
    PRIMARY KEY (ingredient_id, unit)
);

CREATE TABLE offering.ingredient_request (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    name            TEXT        NOT NULL,
    note            TEXT        NOT NULL DEFAULT '',
    status          TEXT        NOT NULL CHECK (status IN ('OPEN', 'ADDED', 'REFUSED')),
    ingredient_id   UUID        REFERENCES catalogue.ingredient (id),
    answer          TEXT,
    created_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX ingredient_request_organisation ON offering.ingredient_request (organisation_id);
CREATE INDEX ingredient_request_status ON offering.ingredient_request (status, created_at);
CREATE INDEX ingredient_request_ingredient ON offering.ingredient_request (ingredient_id);

CREATE TABLE offering.recipe (
    id                UUID        PRIMARY KEY,
    organisation_id   UUID        NOT NULL REFERENCES partner.organisation (id),
    -- Other nutritionists may use its meals in their plans.
    shared            BOOLEAN     NOT NULL DEFAULT FALSE,
    safety_blocked_at TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL,
    version           BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX recipe_organisation ON offering.recipe (organisation_id);

-- A published version is never changed; an edit makes the next version.
CREATE TABLE offering.recipe_version (
    id                 UUID        PRIMARY KEY,
    recipe_id          UUID        NOT NULL REFERENCES offering.recipe (id),
    organisation_id    UUID        NOT NULL REFERENCES partner.organisation (id),
    version_no         INTEGER     NOT NULL,
    status             TEXT        NOT NULL CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'CHANGES_REQUESTED', 'APPROVED', 'PUBLISHED', 'SUPERSEDED', 'WITHDRAWN')),
    submitted_by       UUID        REFERENCES identity.user_account (id),
    submitted_at       TIMESTAMPTZ,
    reviewed_by        UUID        REFERENCES identity.user_account (id),
    reviewed_at        TIMESTAMPTZ,
    reason             TEXT,
    published_at       TIMESTAMPTZ,
    name               TEXT        NOT NULL,
    description        TEXT        NOT NULL,
    category           TEXT        NOT NULL CHECK (category IN (
        'BREAKFAST', 'MORNING_DRINK', 'LUNCH', 'AFTERNOON_SNACK', 'DINNER')),
    cuisine            TEXT        NOT NULL,
    prep_minutes       INTEGER     NOT NULL CHECK (prep_minutes >= 0),
    cook_minutes       INTEGER     NOT NULL CHECK (cook_minutes >= 0),
    servings           INTEGER     NOT NULL CHECK (servings > 0),
    serving_size_g     INTEGER     NOT NULL CHECK (serving_size_g > 0),
    for_sale           BOOLEAN     NOT NULL,
    storage            TEXT,
    max_storage_celsius NUMERIC(4, 1),
    min_core_celsius   NUMERIC(4, 1),
    shelf_life_days    INTEGER     CHECK (shelf_life_days > 0),
    reheating          TEXT,
    media_url          TEXT,
    source_type        TEXT        NOT NULL CHECK (source_type IN ('ORIGINAL_WORK', 'OWN_REGISTERED', 'LICENSED')),
    source_title       TEXT,
    source_author      TEXT,
    source_link        TEXT,
    licence            TEXT,
    licence_until      DATE,
    licence_unlimited  BOOLEAN     NOT NULL DEFAULT FALSE,
    commercial_rights  BOOLEAN     NOT NULL,
    rights_declared    BOOLEAN     NOT NULL,
    licence_file       BYTEA,
    licence_file_type  TEXT,
    licence_warned     BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at         TIMESTAMPTZ NOT NULL,
    version            BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT recipe_version_no UNIQUE (recipe_id, version_no)
);
CREATE INDEX recipe_version_organisation ON offering.recipe_version (organisation_id);
CREATE INDEX recipe_version_status ON offering.recipe_version (status, submitted_at);
CREATE INDEX recipe_version_submitted_by ON offering.recipe_version (submitted_by);
CREATE INDEX recipe_version_reviewed_by ON offering.recipe_version (reviewed_by);
CREATE UNIQUE INDEX recipe_version_one_published ON offering.recipe_version (recipe_id) WHERE status = 'PUBLISHED';

CREATE TABLE offering.recipe_version_line (
    recipe_version_id UUID           NOT NULL REFERENCES offering.recipe_version (id),
    position          INTEGER        NOT NULL,
    ingredient_id     UUID           NOT NULL REFERENCES catalogue.ingredient (id),
    quantity          NUMERIC(10, 2) NOT NULL CHECK (quantity > 0),
    unit              TEXT           NOT NULL,
    loss_percent      INTEGER        NOT NULL CHECK (loss_percent BETWEEN 0 AND 99),
    note              TEXT,
    PRIMARY KEY (recipe_version_id, position)
);
CREATE INDEX recipe_version_line_ingredient ON offering.recipe_version_line (ingredient_id);

CREATE TABLE offering.recipe_version_step (
    recipe_version_id UUID    NOT NULL REFERENCES offering.recipe_version (id),
    position          INTEGER NOT NULL,
    instruction       TEXT    NOT NULL,
    PRIMARY KEY (recipe_version_id, position)
);

-- Warnings the nutritionist added on top of the ingredients' allergens. There is no way to take one of those away.
CREATE TABLE offering.recipe_version_allergen (
    recipe_version_id UUID NOT NULL REFERENCES offering.recipe_version (id),
    allergen          TEXT NOT NULL,
    PRIMARY KEY (recipe_version_id, allergen)
);

-- A link to somebody else's public work: shown as educational only, never a recipe and never for sale.
CREATE TABLE offering.reference (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    status          TEXT        NOT NULL CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'CHANGES_REQUESTED', 'APPROVED', 'PUBLISHED', 'SUPERSEDED', 'WITHDRAWN')),
    submitted_by    UUID        REFERENCES identity.user_account (id),
    submitted_at    TIMESTAMPTZ,
    reviewed_by     UUID        REFERENCES identity.user_account (id),
    reviewed_at     TIMESTAMPTZ,
    reason          TEXT,
    published_at    TIMESTAMPTZ,
    title           TEXT        NOT NULL,
    creator         TEXT        NOT NULL,
    link            TEXT        NOT NULL,
    description     TEXT        NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX reference_organisation ON offering.reference (organisation_id);
CREATE INDEX reference_status ON offering.reference (status, submitted_at);
CREATE INDEX reference_submitted_by ON offering.reference (submitted_by);
CREATE INDEX reference_reviewed_by ON offering.reference (reviewed_by);

-- What is sold. It follows the recipe's published version; an order freezes the version and the price it was sold at.
CREATE TABLE offering.meal (
    id           UUID          PRIMARY KEY,
    recipe_id    UUID          NOT NULL REFERENCES offering.recipe (id),
    category     TEXT          NOT NULL CHECK (category IN (
        'BREAKFAST', 'MORNING_DRINK', 'LUNCH', 'AFTERNOON_SNACK', 'DINNER')),
    portion_g    INTEGER       NOT NULL CHECK (portion_g > 0),
    packaging    TEXT          NOT NULL,
    use_by_days  INTEGER       NOT NULL CHECK (use_by_days > 0),
    price_cents  INTEGER       NOT NULL CHECK (price_cents > 0),
    tax_percent  NUMERIC(4, 2) NOT NULL CHECK (tax_percent >= 0 AND tax_percent < 100),
    active       BOOLEAN       NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL,
    updated_at   TIMESTAMPTZ   NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX meal_recipe ON offering.meal (recipe_id);

CREATE TABLE offering.meal_kitchen (
    meal_id    UUID NOT NULL REFERENCES offering.meal (id),
    kitchen_id UUID NOT NULL REFERENCES partner.kitchen (id),
    PRIMARY KEY (meal_id, kitchen_id)
);
CREATE INDEX meal_kitchen_kitchen ON offering.meal_kitchen (kitchen_id);

CREATE TABLE offering.plan (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    -- No new week from this Monday on.
    retired_from    DATE,
    created_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX plan_organisation ON offering.plan (organisation_id);

CREATE TABLE offering.plan_version (
    id              UUID        PRIMARY KEY,
    plan_id         UUID        NOT NULL REFERENCES offering.plan (id),
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    version_no      INTEGER     NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'CHANGES_REQUESTED', 'APPROVED', 'PUBLISHED', 'SUPERSEDED', 'WITHDRAWN')),
    submitted_by    UUID        REFERENCES identity.user_account (id),
    submitted_at    TIMESTAMPTZ,
    reviewed_by     UUID        REFERENCES identity.user_account (id),
    reviewed_at     TIMESTAMPTZ,
    reason          TEXT,
    published_at    TIMESTAMPTZ,
    name            TEXT        NOT NULL,
    goal            TEXT        NOT NULL,
    description     TEXT        NOT NULL,
    diet            TEXT        CHECK (diet IN ('VEGETARIAN', 'VEGAN')),
    weeks           INTEGER     NOT NULL CHECK (weeks BETWEEN 1 AND 4),
    first_week      DATE,
    updated_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT plan_version_no UNIQUE (plan_id, version_no)
);
CREATE INDEX plan_version_organisation ON offering.plan_version (organisation_id);
CREATE INDEX plan_version_status ON offering.plan_version (status, submitted_at);
CREATE INDEX plan_version_submitted_by ON offering.plan_version (submitted_by);
CREATE INDEX plan_version_reviewed_by ON offering.plan_version (reviewed_by);
CREATE UNIQUE INDEX plan_version_one_published ON offering.plan_version (plan_id) WHERE status = 'PUBLISHED';

CREATE TABLE offering.plan_version_category (
    plan_version_id UUID NOT NULL REFERENCES offering.plan_version (id),
    category        TEXT NOT NULL,
    PRIMARY KEY (plan_version_id, category)
);

-- Option 0 is the meal of the cell; 1 and 2 are what a customer may swap it for.
CREATE TABLE offering.plan_slot (
    plan_version_id UUID    NOT NULL REFERENCES offering.plan_version (id),
    week_no         INTEGER NOT NULL CHECK (week_no BETWEEN 1 AND 4),
    weekday         TEXT    NOT NULL,
    category        TEXT    NOT NULL,
    option_no       INTEGER NOT NULL CHECK (option_no BETWEEN 0 AND 2),
    meal_id         UUID    NOT NULL REFERENCES offering.meal (id),
    PRIMARY KEY (plan_version_id, week_no, weekday, category, option_no)
);
CREATE INDEX plan_slot_meal ON offering.plan_slot (meal_id);

-- What a customer wants to eat. Never an allergy: only that they confirmed having none, as a consent record.
CREATE TABLE customer.dietary_profile (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES identity.user_account (id),
    diet       TEXT        CHECK (diet IN ('VEGETARIAN', 'VEGAN')),
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT dietary_profile_user UNIQUE (user_id)
);
CREATE TABLE customer.excluded_ingredient (
    profile_id    UUID NOT NULL REFERENCES customer.dietary_profile (id),
    ingredient_id UUID NOT NULL REFERENCES catalogue.ingredient (id),
    PRIMARY KEY (profile_id, ingredient_id)
);
CREATE INDEX excluded_ingredient_ingredient ON customer.excluded_ingredient (ingredient_id);
CREATE TABLE customer.liked_cuisine (
    profile_id UUID NOT NULL REFERENCES customer.dietary_profile (id),
    cuisine    TEXT NOT NULL,
    PRIMARY KEY (profile_id, cuisine)
);
CREATE TABLE customer.nutrition_goal (
    profile_id UUID NOT NULL REFERENCES customer.dietary_profile (id),
    goal       TEXT NOT NULL CHECK (goal IN ('HIGH_PROTEIN', 'HIGH_FIBRE', 'LOWER_CALORIE', 'LOWER_CARB')),
    PRIMARY KEY (profile_id, goal)
);
