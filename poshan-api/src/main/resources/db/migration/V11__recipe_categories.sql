-- A tree of categories the operator maintains, and the categories each recipe sits in (a recipe may sit in many).
-- Additive: the previous release ignores both tables.
CREATE TABLE catalogue.category (
    id         UUID        PRIMARY KEY,
    -- Set for categories that came from an import file; null for those the operator made by hand.
    import_key TEXT        UNIQUE,
    name       TEXT        NOT NULL,
    parent_id  UUID        REFERENCES catalogue.category (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);

CREATE INDEX category_parent_idx ON catalogue.category (parent_id);

-- Two siblings (or two roots) cannot share a name.
CREATE UNIQUE INDEX category_sibling_name_idx
    ON catalogue.category (COALESCE(parent_id, '00000000-0000-0000-0000-000000000000'::uuid), lower(name));

CREATE TABLE catalogue.recipe_category (
    recipe_id   UUID NOT NULL REFERENCES catalogue.recipe (id),
    category_id UUID NOT NULL REFERENCES catalogue.category (id),
    PRIMARY KEY (recipe_id, category_id)
);

CREATE INDEX recipe_category_category_idx ON catalogue.recipe_category (category_id);
