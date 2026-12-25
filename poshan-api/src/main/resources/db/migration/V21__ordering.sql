-- Commercial service, stage 3: what customers have ordered. Subscriptions, their service weeks and every single
-- promised meal. Additive: the previous release ignores these tables.
CREATE SCHEMA ordering;

CREATE TABLE ordering.subscription (
    id             UUID        PRIMARY KEY,
    user_id        UUID        NOT NULL REFERENCES identity.user_account (id),
    contract_no    TEXT        NOT NULL,
    plan_id        UUID        NOT NULL REFERENCES offering.plan (id),
    plan_name      TEXT        NOT NULL,
    area_id        UUID        NOT NULL REFERENCES servicearea.area (id),
    status         TEXT        NOT NULL CHECK (status IN (
        'PENDING_PAYMENT', 'ACTIVE', 'PAUSED', 'PAST_DUE', 'CANCELLING', 'ENDED')),
    portions       INTEGER     NOT NULL CHECK (portions BETWEEN 1 AND 10),
    -- All weeks are named by their Monday. "until" and "end" are the first week that is no longer included.
    start_week     DATE        NOT NULL,
    end_week       DATE,
    pause_from     DATE,
    pause_until    DATE,
    pause_reminded BOOLEAN     NOT NULL DEFAULT FALSE,
    payment_method TEXT        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    expires_at     TIMESTAMPTZ NOT NULL,
    ended_at       TIMESTAMPTZ,
    version        BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT subscription_contract_no UNIQUE (contract_no),
    CONSTRAINT subscription_pause CHECK ((pause_from IS NULL) = (pause_until IS NULL) AND pause_from < pause_until)
);
CREATE INDEX subscription_plan ON ordering.subscription (plan_id);
CREATE INDEX subscription_area ON ordering.subscription (area_id);
CREATE INDEX subscription_status ON ordering.subscription (status);
CREATE INDEX subscription_user ON ordering.subscription (user_id);
CREATE UNIQUE INDEX subscription_one_per_user ON ordering.subscription (user_id) WHERE status <> 'ENDED';

CREATE TABLE ordering.subscription_category (
    subscription_id UUID NOT NULL REFERENCES ordering.subscription (id),
    category        TEXT NOT NULL,
    PRIMARY KEY (subscription_id, category)
);
CREATE TABLE ordering.subscription_day (
    subscription_id UUID NOT NULL REFERENCES ordering.subscription (id),
    weekday         TEXT NOT NULL,
    PRIMARY KEY (subscription_id, weekday)
);
CREATE TABLE ordering.subscription_window (
    subscription_id UUID NOT NULL REFERENCES ordering.subscription (id),
    delivery_window TEXT NOT NULL,
    PRIMARY KEY (subscription_id, delivery_window)
);

CREATE TABLE ordering.service_week (
    id                 UUID        PRIMARY KEY,
    subscription_id    UUID        NOT NULL REFERENCES ordering.subscription (id),
    user_id            UUID        NOT NULL REFERENCES identity.user_account (id),
    area_id            UUID        NOT NULL REFERENCES servicearea.area (id),
    week               DATE        NOT NULL,
    status             TEXT        NOT NULL CHECK (status IN ('OPEN', 'LOCKED', 'PAID', 'UNPAID', 'CANCELLED')),
    -- The first week is paid at the checkout, before its lock.
    prepaid            BOOLEAN     NOT NULL DEFAULT FALSE,
    charge_id          UUID        REFERENCES payment.charge (id),
    delivery_fee_cents INTEGER     NOT NULL DEFAULT 0,
    decline_announced  BOOLEAN     NOT NULL DEFAULT FALSE,
    locked_at          TIMESTAMPTZ,
    version            BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT service_week_once UNIQUE (subscription_id, week)
);
CREATE INDEX service_week_user ON ordering.service_week (user_id, week);
CREATE INDEX service_week_area ON ordering.service_week (area_id, week);
CREATE INDEX service_week_status ON ordering.service_week (status, week);
CREATE INDEX service_week_charge ON ordering.service_week (charge_id);

CREATE TABLE ordering.customer_meal (
    id                UUID          PRIMARY KEY,
    service_week_id   UUID          NOT NULL REFERENCES ordering.service_week (id),
    subscription_id   UUID          NOT NULL REFERENCES ordering.subscription (id),
    user_id           UUID          NOT NULL REFERENCES identity.user_account (id),
    service_date      DATE          NOT NULL,
    category          TEXT          NOT NULL,
    portion_no        INTEGER       NOT NULL,
    status            TEXT          NOT NULL CHECK (status IN (
        'SCHEDULED', 'SKIPPED', 'ASSIGNED', 'ACCEPTED', 'IN_PREPARATION', 'PACKED', 'OUT_FOR_DELIVERY',
        'DELIVERED', 'FAILED', 'CANCELLED')),
    reason            TEXT          CHECK (reason IN (
        'CUSTOMER', 'WISHES', 'NOT_AVAILABLE', 'NO_WINDOW', 'NO_ADDRESS', 'NOT_PAID', 'ENDED', 'SAFETY',
        'NO_KITCHEN', 'KITCHEN_FAILED', 'NO_COURIER', 'DELIVERY_FAILED', 'CUSTOMER_ABSENT')),
    chosen            BOOLEAN       NOT NULL DEFAULT FALSE,
    delivery_window   TEXT,
    -- Null only for a slot that never had a meal.
    meal_id           UUID          REFERENCES offering.meal (id),
    recipe_id         UUID          REFERENCES offering.recipe (id),
    recipe_version_id UUID          REFERENCES offering.recipe_version (id),
    name              TEXT          NOT NULL DEFAULT '',
    price_cents       INTEGER       NOT NULL DEFAULT 0,
    tax_percent       NUMERIC(4, 2) NOT NULL DEFAULT 0,
    kitchen_id        UUID          REFERENCES partner.kitchen (id),
    courier_id        UUID          REFERENCES partner.organisation (id),
    -- Somebody else cooks or delivers than was announced.
    changed           BOOLEAN       NOT NULL DEFAULT FALSE,
    -- Shown to the customer while the food is on its way.
    driver            TEXT,
    expected_at       TIMESTAMPTZ,
    handover_code     TEXT,
    delivered_at      TIMESTAMPTZ,
    version           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT customer_meal_once UNIQUE (subscription_id, service_date, category, portion_no)
);
CREATE INDEX customer_meal_week ON ordering.customer_meal (service_week_id);
CREATE INDEX customer_meal_user ON ordering.customer_meal (user_id, service_date);
CREATE INDEX customer_meal_meal ON ordering.customer_meal (meal_id);
CREATE INDEX customer_meal_recipe ON ordering.customer_meal (recipe_id);
CREATE INDEX customer_meal_recipe_version ON ordering.customer_meal (recipe_version_id);
CREATE INDEX customer_meal_kitchen ON ordering.customer_meal (kitchen_id);
CREATE INDEX customer_meal_courier ON ordering.customer_meal (courier_id);

CREATE TABLE ordering.meal_problem (
    id               UUID        PRIMARY KEY,
    customer_meal_id UUID        NOT NULL REFERENCES ordering.customer_meal (id),
    user_id          UUID        NOT NULL REFERENCES identity.user_account (id),
    description      TEXT        NOT NULL,
    photo            BYTEA,
    photo_type       TEXT,
    status           TEXT        NOT NULL CHECK (status IN ('OPEN', 'DECIDED')),
    refund_percent   INTEGER     CHECK (refund_percent BETWEEN 0 AND 100),
    answer           TEXT,
    decided_by       UUID        REFERENCES identity.user_account (id),
    created_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT meal_problem_once UNIQUE (customer_meal_id)
);
CREATE INDEX meal_problem_user ON ordering.meal_problem (user_id);
CREATE INDEX meal_problem_status ON ordering.meal_problem (status, created_at);
CREATE INDEX meal_problem_decided_by ON ordering.meal_problem (decided_by);

-- Everything that came in through the public "cancel contracts here" page, whether it matched a contract or not.
CREATE TABLE ordering.cancellation (
    id              UUID        PRIMARY KEY,
    name            TEXT        NOT NULL,
    email           TEXT        NOT NULL,
    contract_no     TEXT        NOT NULL,
    received_at     TIMESTAMPTZ NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN ('APPLIED', 'IN_CHECK', 'REFUSED')),
    subscription_id UUID        REFERENCES ordering.subscription (id),
    end_week        DATE,
    decided_by      UUID        REFERENCES identity.user_account (id),
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX cancellation_status ON ordering.cancellation (status, received_at);
CREATE INDEX cancellation_subscription ON ordering.cancellation (subscription_id);
CREATE INDEX cancellation_decided_by ON ordering.cancellation (decided_by);
