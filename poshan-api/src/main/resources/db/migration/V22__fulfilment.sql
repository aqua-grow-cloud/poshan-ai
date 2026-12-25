-- Commercial service, stage 4: who cooks what. What kitchens can do, the work they are asked for, boxes, ingredient
-- lots and everything that needs an operator. Additive: the previous release ignores these tables.
CREATE SCHEMA fulfilment;

-- What a partner is paid. A row is never changed: a new rate gets a later first day.
CREATE TABLE payment.partner_rate (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    kind            TEXT        NOT NULL CHECK (kind IN ('PORTION_COOKED', 'BOX_DELIVERED', 'PORTION_CONTENT')),
    amount_cents    INTEGER     NOT NULL CHECK (amount_cents >= 0),
    valid_from      DATE        NOT NULL,
    set_by          UUID        NOT NULL REFERENCES identity.user_account (id),
    created_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX partner_rate_lookup ON payment.partner_rate (organisation_id, kind, valid_from);
CREATE INDEX partner_rate_set_by ON payment.partner_rate (set_by);

-- The id is the id of the kitchen. This row is also the lock that keeps capacity from being promised twice.
CREATE TABLE fulfilment.kitchen_setup (
    id             UUID    PRIMARY KEY REFERENCES partner.kitchen (id),
    daily_portions INTEGER NOT NULL CHECK (daily_portions >= 0),
    version        BIGINT  NOT NULL DEFAULT 0
);
CREATE TABLE fulfilment.kitchen_hours (
    kitchen_id UUID NOT NULL REFERENCES fulfilment.kitchen_setup (id),
    weekday    TEXT NOT NULL,
    opens      TIME NOT NULL,
    closes     TIME NOT NULL,
    PRIMARY KEY (kitchen_id, weekday),
    CONSTRAINT kitchen_hours_order CHECK (opens < closes)
);
CREATE TABLE fulfilment.kitchen_category (
    kitchen_id   UUID    NOT NULL REFERENCES fulfilment.kitchen_setup (id),
    category     TEXT    NOT NULL,
    max_portions INTEGER CHECK (max_portions >= 0),
    PRIMARY KEY (kitchen_id, category)
);
CREATE TABLE fulfilment.kitchen_cuisine (
    kitchen_id UUID NOT NULL REFERENCES fulfilment.kitchen_setup (id),
    cuisine    TEXT NOT NULL,
    PRIMARY KEY (kitchen_id, cuisine)
);
CREATE TABLE fulfilment.kitchen_diet (
    kitchen_id UUID NOT NULL REFERENCES fulfilment.kitchen_setup (id),
    diet       TEXT NOT NULL,
    PRIMARY KEY (kitchen_id, diet)
);
-- Another number of portions for one production day; 0 means closed.
CREATE TABLE fulfilment.kitchen_day (
    kitchen_id UUID    NOT NULL REFERENCES fulfilment.kitchen_setup (id),
    day        DATE    NOT NULL,
    portions   INTEGER NOT NULL CHECK (portions >= 0),
    PRIMARY KEY (kitchen_id, day)
);

-- Something that threatens confirmed meals and needs a person.
CREATE TABLE fulfilment.work_case (
    id              UUID        PRIMARY KEY,
    kind            TEXT        NOT NULL,
    case_key        TEXT        NOT NULL,
    area_id         UUID        NOT NULL REFERENCES servicearea.area (id),
    week            DATE        NOT NULL,
    kitchen_id      UUID        REFERENCES partner.kitchen (id),
    critical        BOOLEAN     NOT NULL,
    cause           TEXT        NOT NULL,
    deadline        TIMESTAMPTZ NOT NULL,
    replace_id      UUID        REFERENCES catalogue.ingredient (id),
    substitute_id   UUID        REFERENCES catalogue.ingredient (id),
    photo           BYTEA,
    photo_type      TEXT,
    owner_id        UUID        REFERENCES identity.user_account (id),
    opened_at       TIMESTAMPTZ NOT NULL,
    escalated_at    TIMESTAMPTZ,
    outcome         TEXT,
    close_reason    TEXT,
    closed_by       UUID        REFERENCES identity.user_account (id),
    closed_at       TIMESTAMPTZ,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX work_case_one_open ON fulfilment.work_case (case_key) WHERE closed_at IS NULL;
CREATE INDEX work_case_open ON fulfilment.work_case (closed_at, deadline);
CREATE INDEX work_case_area ON fulfilment.work_case (area_id, week);
CREATE INDEX work_case_kitchen ON fulfilment.work_case (kitchen_id);
CREATE INDEX work_case_replace ON fulfilment.work_case (replace_id);
CREATE INDEX work_case_substitute ON fulfilment.work_case (substitute_id);
CREATE INDEX work_case_owner ON fulfilment.work_case (owner_id);
CREATE INDEX work_case_closed_by ON fulfilment.work_case (closed_by);
CREATE TABLE fulfilment.work_case_meal (
    case_id          UUID NOT NULL REFERENCES fulfilment.work_case (id),
    customer_meal_id UUID NOT NULL REFERENCES ordering.customer_meal (id) ON DELETE CASCADE,
    PRIMARY KEY (case_id, customer_meal_id)
);
CREATE INDEX work_case_meal_meal ON fulfilment.work_case_meal (customer_meal_id);

-- One meal for one kitchen on one day. Work that moves to another kitchen gets a new row; the old one stays.
CREATE TABLE fulfilment.batch (
    id                 UUID         PRIMARY KEY,
    area_id            UUID         NOT NULL REFERENCES servicearea.area (id),
    kitchen_id         UUID         NOT NULL REFERENCES partner.kitchen (id),
    week               DATE         NOT NULL,
    service_date       DATE         NOT NULL,
    production_date    DATE         NOT NULL,
    meal_id            UUID         NOT NULL REFERENCES offering.meal (id),
    recipe_id          UUID         NOT NULL REFERENCES offering.recipe (id),
    recipe_version_id  UUID         NOT NULL REFERENCES offering.recipe_version (id),
    category           TEXT         NOT NULL,
    name               TEXT         NOT NULL,
    portions           INTEGER      NOT NULL CHECK (portions >= 0),
    status             TEXT         NOT NULL CHECK (status IN (
        'PLANNED', 'PROPOSED', 'ACCEPTED', 'IN_PREPARATION', 'PREPARED', 'PACKED', 'HANDED_OVER', 'REJECTED',
        'EXPIRED', 'CANCELLED', 'FAILED')),
    why                TEXT         NOT NULL,
    reason             TEXT,
    asked_at           TIMESTAMPTZ,
    respond_by         TIMESTAMPTZ,
    decided_by         UUID         REFERENCES identity.user_account (id),
    pay_cents          INTEGER,
    held_by            UUID         REFERENCES fulfilment.work_case (id),
    change_note        TEXT,
    replaced_id        UUID         REFERENCES catalogue.ingredient (id),
    substitute_id      UUID         REFERENCES catalogue.ingredient (id),
    core_celsius       NUMERIC(5, 1),
    chilled_celsius    NUMERIC(5, 1),
    measured_by        UUID         REFERENCES identity.user_account (id),
    measured_at        TIMESTAMPTZ,
    version            BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX batch_kitchen_day ON fulfilment.batch (kitchen_id, production_date);
CREATE INDEX batch_area_week ON fulfilment.batch (area_id, week, status);
CREATE INDEX batch_status ON fulfilment.batch (status, respond_by);
CREATE INDEX batch_meal_of ON fulfilment.batch (meal_id);
CREATE INDEX batch_recipe ON fulfilment.batch (recipe_id);
CREATE INDEX batch_recipe_version ON fulfilment.batch (recipe_version_id);
CREATE INDEX batch_held_by ON fulfilment.batch (held_by);
CREATE INDEX batch_decided_by ON fulfilment.batch (decided_by);
CREATE INDEX batch_replaced ON fulfilment.batch (replaced_id);
CREATE INDEX batch_substitute ON fulfilment.batch (substitute_id);
CREATE INDEX batch_measured_by ON fulfilment.batch (measured_by);

CREATE TABLE fulfilment.batch_meal (
    id               UUID    PRIMARY KEY,
    batch_id         UUID    NOT NULL REFERENCES fulfilment.batch (id),
    customer_meal_id UUID    NOT NULL REFERENCES ordering.customer_meal (id),
    user_id          UUID    NOT NULL REFERENCES identity.user_account (id),
    delivery_window  TEXT    NOT NULL,
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    version          BIGINT  NOT NULL DEFAULT 0
);
-- A portion is cooked by one kitchen at a time.
CREATE UNIQUE INDEX batch_meal_once ON fulfilment.batch_meal (customer_meal_id) WHERE active;
CREATE INDEX batch_meal_batch ON fulfilment.batch_meal (batch_id);
CREATE INDEX batch_meal_history ON fulfilment.batch_meal (customer_meal_id);
CREATE INDEX batch_meal_user ON fulfilment.batch_meal (user_id);

CREATE TABLE fulfilment.batch_lot (
    id            UUID        PRIMARY KEY,
    batch_id      UUID        NOT NULL REFERENCES fulfilment.batch (id),
    ingredient_id UUID        NOT NULL REFERENCES catalogue.ingredient (id),
    supplier      TEXT        NOT NULL,
    lot_no        TEXT        NOT NULL,
    recorded_by   UUID        NOT NULL REFERENCES identity.user_account (id),
    recorded_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT batch_lot_once UNIQUE (batch_id, ingredient_id, supplier, lot_no)
);
CREATE INDEX batch_lot_ingredient ON fulfilment.batch_lot (ingredient_id);
CREATE INDEX batch_lot_trace ON fulfilment.batch_lot (lower(lot_no));
CREATE INDEX batch_lot_recorded_by ON fulfilment.batch_lot (recorded_by);

-- Everything one kitchen sends to one customer in one delivery window.
CREATE TABLE fulfilment.box (
    id              UUID         PRIMARY KEY,
    code            TEXT         NOT NULL,
    kitchen_id      UUID         NOT NULL REFERENCES partner.kitchen (id),
    area_id         UUID         NOT NULL REFERENCES servicearea.area (id),
    user_id         UUID         NOT NULL REFERENCES identity.user_account (id),
    first_name      TEXT         NOT NULL,
    week            DATE         NOT NULL,
    service_date    DATE         NOT NULL,
    delivery_window TEXT         NOT NULL,
    status          TEXT         NOT NULL CHECK (status IN ('OPEN', 'PACKED', 'HANDED_OVER', 'CANCELLED')),
    needs_check     BOOLEAN      NOT NULL DEFAULT FALSE,
    celsius         NUMERIC(5, 1),
    packed_by       UUID         REFERENCES identity.user_account (id),
    packed_at       TIMESTAMPTZ,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT box_code UNIQUE (code)
);
CREATE INDEX box_kitchen ON fulfilment.box (kitchen_id, service_date, delivery_window);
CREATE UNIQUE INDEX box_one_open ON fulfilment.box (kitchen_id, user_id, service_date, delivery_window)
    WHERE status = 'OPEN';
CREATE INDEX box_area ON fulfilment.box (area_id, service_date);
CREATE INDEX box_user ON fulfilment.box (user_id);
CREATE INDEX box_packed_by ON fulfilment.box (packed_by);

CREATE TABLE fulfilment.box_meal (
    id               UUID        PRIMARY KEY,
    box_id           UUID        NOT NULL REFERENCES fulfilment.box (id),
    customer_meal_id UUID        NOT NULL REFERENCES ordering.customer_meal (id),
    batch_id         UUID        NOT NULL REFERENCES fulfilment.batch (id),
    code             TEXT        NOT NULL,
    packed_at        TIMESTAMPTZ,
    removed          BOOLEAN     NOT NULL DEFAULT FALSE,
    version          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT box_meal_code UNIQUE (code)
);
CREATE UNIQUE INDEX box_meal_once ON fulfilment.box_meal (customer_meal_id) WHERE NOT removed;
CREATE INDEX box_meal_box ON fulfilment.box_meal (box_id);
CREATE INDEX box_meal_batch ON fulfilment.box_meal (batch_id);
