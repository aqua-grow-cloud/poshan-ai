-- Classification attributes, as in a product catalogue: an attribute class ("Gut health") is attached to categories,
-- holds attributes ("Fibre": low / medium / high) and each recipe carries chosen values. Additive: the previous
-- release ignores these tables.
CREATE TABLE catalogue.attribute_class (
    id         UUID        PRIMARY KEY,
    name       TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX attribute_class_name_idx ON catalogue.attribute_class (lower(name));

-- A class applies to a recipe that sits in one of these categories or anywhere below one.
CREATE TABLE catalogue.attribute_class_category (
    class_id    UUID NOT NULL REFERENCES catalogue.attribute_class (id),
    category_id UUID NOT NULL REFERENCES catalogue.category (id),
    PRIMARY KEY (class_id, category_id)
);
CREATE INDEX attribute_class_category_category_idx ON catalogue.attribute_class_category (category_id);

CREATE TABLE catalogue.attribute (
    id         UUID        PRIMARY KEY,
    class_id   UUID        NOT NULL REFERENCES catalogue.attribute_class (id),
    name       TEXT        NOT NULL,
    kind       TEXT        NOT NULL CHECK (kind IN ('SINGLE', 'MULTI', 'YES_NO')),
    position   INTEGER     NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX attribute_name_idx ON catalogue.attribute (class_id, lower(name));

CREATE TABLE catalogue.attribute_option (
    id           UUID    PRIMARY KEY,
    attribute_id UUID    NOT NULL REFERENCES catalogue.attribute (id),
    label        TEXT    NOT NULL,
    position     INTEGER NOT NULL,
    version      BIGINT  NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX attribute_option_label_idx ON catalogue.attribute_option (attribute_id, lower(label));

CREATE TABLE catalogue.recipe_attribute_option (
    recipe_id UUID NOT NULL REFERENCES catalogue.recipe (id),
    option_id UUID NOT NULL REFERENCES catalogue.attribute_option (id),
    PRIMARY KEY (recipe_id, option_id)
);
CREATE INDEX recipe_attribute_option_option_idx ON catalogue.recipe_attribute_option (option_id);
