-- Milestone 3, part 1: the global catalogue of ingredients and recipes, loaded by the operator's import and
-- published after review. Additive: the previous release ignores these tables. Nutrition totals are never
-- stored; they are computed from these rows.
CREATE SCHEMA catalogue;

CREATE TABLE catalogue.composition_source (
    id         UUID        PRIMARY KEY,
    name       TEXT        NOT NULL,
    version    TEXT        NOT NULL,
    licence    TEXT        NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT composition_source_name_version_key UNIQUE (name, version)
);

CREATE TABLE catalogue.ingredient (
    id                UUID        PRIMARY KEY,
    import_key        TEXT        NOT NULL,
    name              TEXT        NOT NULL,
    german_shelf_name TEXT,
    purchase_channel  TEXT        NOT NULL CHECK (purchase_channel IN ('SUPERMARKET', 'INDIAN_STORE')),
    grocery_category  TEXT        NOT NULL,
    diet_class        TEXT        NOT NULL CHECK (diet_class IN ('VEGAN', 'VEGETARIAN', 'ANIMAL')),
    status            TEXT        NOT NULL CHECK (status IN ('DRAFT', 'REVIEWED', 'PUBLISHED')),
    reviewed_by       UUID        REFERENCES identity.user_account (id),
    published_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    version           BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT ingredient_import_key_key UNIQUE (import_key)
);
CREATE UNIQUE INDEX ingredient_name_key ON catalogue.ingredient (lower(name));
CREATE INDEX ingredient_status ON catalogue.ingredient (status);

-- Per 100 g. A null value means "data missing" and is never treated as zero.
CREATE TABLE catalogue.ingredient_composition (
    id                UUID          PRIMARY KEY,
    ingredient_id     UUID          NOT NULL REFERENCES catalogue.ingredient (id),
    source_id         UUID          NOT NULL REFERENCES catalogue.composition_source (id),
    source_record_ref TEXT          NOT NULL,
    kcal              NUMERIC(7, 2) CHECK (kcal >= 0),
    protein_g         NUMERIC(7, 2) CHECK (protein_g >= 0),
    carbs_g           NUMERIC(7, 2) CHECK (carbs_g >= 0),
    fat_g             NUMERIC(7, 2) CHECK (fat_g >= 0),
    fibre_g           NUMERIC(7, 2) CHECK (fibre_g >= 0),
    updated_at        TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ingredient_composition_ingredient_key UNIQUE (ingredient_id)
);
CREATE INDEX ingredient_composition_source ON catalogue.ingredient_composition (source_id);

-- EU list of 14 allergens. Informational only: the product makes no allergy-safety promise (ADR 0001).
CREATE TABLE catalogue.ingredient_allergen (
    ingredient_id UUID NOT NULL REFERENCES catalogue.ingredient (id),
    allergen      TEXT NOT NULL CHECK (allergen IN (
        'CELERY', 'CEREALS_CONTAINING_GLUTEN', 'CRUSTACEANS', 'EGGS', 'FISH', 'LUPIN', 'MILK', 'MOLLUSCS',
        'MUSTARD', 'NUTS', 'PEANUTS', 'SESAME', 'SOYBEANS', 'SULPHITES')),
    PRIMARY KEY (ingredient_id, allergen)
);

CREATE TABLE catalogue.recipe (
    id               UUID        PRIMARY KEY,
    import_key       TEXT        NOT NULL,
    name             TEXT        NOT NULL,
    description      TEXT        NOT NULL DEFAULT '',
    cuisine          TEXT        NOT NULL,
    prep_minutes     INTEGER     NOT NULL CHECK (prep_minutes >= 0),
    cook_minutes     INTEGER     NOT NULL CHECK (cook_minutes >= 0),
    difficulty       TEXT        NOT NULL CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    servings         INTEGER     NOT NULL CHECK (servings > 0),
    status           TEXT        NOT NULL CHECK (status IN ('DRAFT', 'REVIEWED', 'PUBLISHED')),
    -- AI_ADAPTED recipes arrive with milestone 4.
    origin           TEXT        NOT NULL DEFAULT 'KNOWLEDGE_BASE' CHECK (origin IN ('KNOWLEDGE_BASE')),
    source_video_ref TEXT,
    reviewed_by      UUID        REFERENCES identity.user_account (id),
    published_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT recipe_import_key_key UNIQUE (import_key)
);
CREATE INDEX recipe_status_cuisine ON catalogue.recipe (status, cuisine);

CREATE TABLE catalogue.recipe_ingredient (
    recipe_id          UUID           NOT NULL REFERENCES catalogue.recipe (id),
    position           INTEGER        NOT NULL,
    ingredient_id      UUID           NOT NULL REFERENCES catalogue.ingredient (id),
    quantity_g         NUMERIC(10, 2) NOT NULL CHECK (quantity_g > 0),
    -- An informal amount ("a handful") converted to grams by the pipeline: flagged, never silently exact.
    quantity_estimated BOOLEAN        NOT NULL DEFAULT FALSE,
    note               TEXT,
    PRIMARY KEY (recipe_id, position)
);
CREATE INDEX recipe_ingredient_ingredient ON catalogue.recipe_ingredient (ingredient_id);

CREATE TABLE catalogue.recipe_step (
    recipe_id   UUID    NOT NULL REFERENCES catalogue.recipe (id),
    position    INTEGER NOT NULL,
    instruction TEXT    NOT NULL,
    PRIMARY KEY (recipe_id, position)
);

-- Derived from the ingredients when a recipe is published; never typed in by hand.
CREATE TABLE catalogue.recipe_diet_tag (
    recipe_id UUID NOT NULL REFERENCES catalogue.recipe (id),
    tag       TEXT NOT NULL CHECK (tag IN ('VEGETARIAN', 'VEGAN')),
    PRIMARY KEY (recipe_id, tag)
);
