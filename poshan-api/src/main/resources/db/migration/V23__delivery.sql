-- Commercial service, stage 5: from the kitchen to the door. Runs, offers to delivery partners, one record per box,
-- recalls, and what partners have earned. Additive: the previous release ignores these tables.
CREATE TABLE fulfilment.delivery_run (
    id                   UUID          PRIMARY KEY,
    code                 TEXT          NOT NULL,
    area_id              UUID          NOT NULL REFERENCES servicearea.area (id),
    kitchen_id           UUID          NOT NULL REFERENCES partner.kitchen (id),
    week                 DATE          NOT NULL,
    service_date         DATE          NOT NULL,
    delivery_window      TEXT          NOT NULL,
    pickup_at            TIMESTAMPTZ   NOT NULL,
    window_from          TIMESTAMPTZ   NOT NULL,
    window_to            TIMESTAMPTZ   NOT NULL,
    status               TEXT          NOT NULL CHECK (status IN (
        'SUGGESTED', 'SEARCHING', 'ACCEPTED', 'COLLECTED', 'EN_ROUTE', 'FINISHED', 'CANCELLED')),
    -- The boxes are with a driver who broke down, not in the kitchen.
    taken_over_from      UUID          REFERENCES fulfilment.delivery_run (id),
    courier_id           UUID          REFERENCES partner.organisation (id),
    driver_id            UUID          REFERENCES identity.user_account (id),
    driver_name          TEXT,
    pay_cents            INTEGER,
    assigned_by          UUID          REFERENCES identity.user_account (id),
    assign_note          TEXT,
    kitchen_confirmed_by UUID          REFERENCES identity.user_account (id),
    kitchen_confirmed_at TIMESTAMPTZ,
    driver_confirmed_by  UUID          REFERENCES identity.user_account (id),
    driver_confirmed_at  TIMESTAMPTZ,
    boxes_handed_over    INTEGER,
    handover_celsius     NUMERIC(5, 1),
    started_at           TIMESTAMPTZ,
    finished_at          TIMESTAMPTZ,
    note                 TEXT,
    version              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT delivery_run_code UNIQUE (code)
);
CREATE INDEX delivery_run_area ON fulfilment.delivery_run (area_id, week);
CREATE INDEX delivery_run_kitchen ON fulfilment.delivery_run (kitchen_id, service_date);
CREATE INDEX delivery_run_status ON fulfilment.delivery_run (status, pickup_at);
CREATE INDEX delivery_run_courier ON fulfilment.delivery_run (courier_id, pickup_at);
CREATE INDEX delivery_run_taken_over ON fulfilment.delivery_run (taken_over_from);
CREATE INDEX delivery_run_assigned_by ON fulfilment.delivery_run (assigned_by);
CREATE INDEX delivery_run_kitchen_by ON fulfilment.delivery_run (kitchen_confirmed_by);
CREATE INDEX delivery_run_driver_by ON fulfilment.delivery_run (driver_confirmed_by);
-- One person drives one run at a time, even when two offers are accepted at the same moment.
CREATE UNIQUE INDEX delivery_run_one_per_driver
    ON fulfilment.delivery_run (driver_id, service_date, delivery_window)
    WHERE status IN ('ACCEPTED', 'COLLECTED', 'EN_ROUTE');
CREATE INDEX delivery_run_driver ON fulfilment.delivery_run (driver_id);

CREATE TABLE fulfilment.delivery (
    id                 UUID        PRIMARY KEY,
    box_id             UUID        NOT NULL REFERENCES fulfilment.box (id),
    run_id             UUID        NOT NULL REFERENCES fulfilment.delivery_run (id),
    stop_no            INTEGER     NOT NULL,
    postcode           TEXT        NOT NULL,
    status             TEXT        NOT NULL CHECK (status IN (
        'WAITING', 'COLLECTED', 'EN_ROUTE', 'DELIVERED', 'FAILED', 'CANCELLED')),
    handover_code      TEXT        NOT NULL,
    wrong_codes        INTEGER     NOT NULL DEFAULT 0,
    kitchen_scanned_at TIMESTAMPTZ,
    driver_scanned_at  TIMESTAMPTZ,
    expected_at        TIMESTAMPTZ,
    contacted_at       TIMESTAMPTZ,
    proof              TEXT        CHECK (proof IN ('CODE', 'PHOTO')),
    photo              BYTEA,
    photo_type         TEXT,
    failure            TEXT        CHECK (failure IN ('CUSTOMER_ABSENT', 'DAMAGED', 'ADDRESS_NOT_FOUND', 'OTHER')),
    note               TEXT,
    finished_at        TIMESTAMPTZ,
    finished_by        UUID        REFERENCES identity.user_account (id),
    version            BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT delivery_one_per_box UNIQUE (box_id)
);
CREATE INDEX delivery_run_stops ON fulfilment.delivery (run_id, stop_no);
CREATE INDEX delivery_finished_by ON fulfilment.delivery (finished_by);

CREATE TABLE fulfilment.delivery_offer (
    id         UUID        PRIMARY KEY,
    run_id     UUID        NOT NULL REFERENCES fulfilment.delivery_run (id),
    courier_id UUID        NOT NULL REFERENCES partner.organisation (id),
    status     TEXT        NOT NULL CHECK (status IN ('OPEN', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'WITHDRAWN')),
    pay_cents  INTEGER     NOT NULL,
    sent_at    TIMESTAMPTZ NOT NULL,
    respond_by TIMESTAMPTZ NOT NULL,
    answer     TEXT,
    version    BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX delivery_offer_run ON fulfilment.delivery_offer (run_id, status);
CREATE INDEX delivery_offer_courier ON fulfilment.delivery_offer (courier_id, status);
CREATE INDEX delivery_offer_open ON fulfilment.delivery_offer (status, respond_by);

CREATE TABLE fulfilment.recall (
    id            UUID        PRIMARY KEY,
    ingredient_id UUID        NOT NULL REFERENCES catalogue.ingredient (id),
    lot_no        TEXT        NOT NULL,
    reason        TEXT        NOT NULL,
    started_by    UUID        NOT NULL REFERENCES identity.user_account (id),
    started_at    TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX recall_once ON fulfilment.recall (ingredient_id, lower(lot_no));
CREATE INDEX recall_started_by ON fulfilment.recall (started_by);

CREATE TABLE payment.statement (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    month           DATE        NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN ('DRAFT', 'APPROVED', 'PAID')),
    total_cents     INTEGER     NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    approved_by     UUID        REFERENCES identity.user_account (id),
    approved_at     TIMESTAMPTZ,
    paid_by         UUID        REFERENCES identity.user_account (id),
    paid_on         DATE,
    bank_reference  TEXT,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT statement_once UNIQUE (organisation_id, month)
);
CREATE INDEX statement_status ON payment.statement (status, month);
CREATE INDEX statement_approved_by ON payment.statement (approved_by);
CREATE INDEX statement_paid_by ON payment.statement (paid_by);

-- One line per finished piece of work: a cooked portion, a delivered box, a served portion of somebody's recipe.
CREATE TABLE payment.earning (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    kind            TEXT        NOT NULL CHECK (kind IN (
        'PORTION_COOKED', 'BOX_DELIVERED', 'PORTION_CONTENT', 'DEDUCTION')),
    -- The portion or delivery that was paid for. No foreign key: this module does not know the others.
    work_id         UUID        NOT NULL,
    day             DATE        NOT NULL,
    description     TEXT        NOT NULL,
    amount_cents    INTEGER     NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN ('OPEN', 'DISPUTED')),
    dispute         TEXT,
    answer          TEXT,
    decided_by      UUID        REFERENCES identity.user_account (id),
    statement_id    UUID        REFERENCES payment.statement (id),
    created_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT earning_once UNIQUE (organisation_id, kind, work_id),
    CONSTRAINT earning_sign CHECK (amount_cents >= 0 OR kind = 'DEDUCTION')
);
CREATE INDEX earning_open ON payment.earning (organisation_id, day) WHERE statement_id IS NULL;
CREATE INDEX earning_statement ON payment.earning (statement_id);
CREATE INDEX earning_disputed ON payment.earning (status, day);
CREATE INDEX earning_decided_by ON payment.earning (decided_by);
