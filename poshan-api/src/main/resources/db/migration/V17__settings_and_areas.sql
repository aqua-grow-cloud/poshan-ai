-- Commercial service, stage 1: business parameters as data, service areas, and customers' delivery addresses.
-- Additive: the previous release ignores these tables.
CREATE SCHEMA settings;

-- One row per proposed change. The value in force on a day is the latest approved one that has started; without one
-- the default in the code applies. Rows are never edited after the decision, so they are the history as well.
CREATE TABLE settings.parameter_change (
    id             UUID        PRIMARY KEY,
    parameter      TEXT        NOT NULL,
    area_id        UUID,
    value          TEXT        NOT NULL,
    previous_value TEXT        NOT NULL,
    effective_from DATE        NOT NULL,
    status         TEXT        NOT NULL CHECK (status IN ('PROPOSED', 'APPROVED', 'REJECTED')),
    proposed_by    UUID        NOT NULL REFERENCES identity.user_account (id),
    proposed_at    TIMESTAMPTZ NOT NULL,
    decided_by     UUID        REFERENCES identity.user_account (id),
    decided_at     TIMESTAMPTZ,
    version        BIGINT      NOT NULL DEFAULT 0,
    -- A change needs two people.
    CONSTRAINT parameter_change_two_people CHECK (decided_by IS NULL OR decided_by <> proposed_by),
    CONSTRAINT parameter_change_decided CHECK ((status = 'PROPOSED') = (decided_by IS NULL))
);
CREATE INDEX parameter_change_lookup ON settings.parameter_change (parameter, status, effective_from);
CREATE INDEX parameter_change_proposed_by ON settings.parameter_change (proposed_by);
CREATE INDEX parameter_change_decided_by ON settings.parameter_change (decided_by);

CREATE SCHEMA servicearea;

CREATE TABLE servicearea.area (
    id         UUID        PRIMARY KEY,
    name       TEXT        NOT NULL,
    time_zone  TEXT        NOT NULL,
    status     TEXT        NOT NULL CHECK (status IN ('PREPARING', 'OPEN', 'CLOSED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX area_name_key ON servicearea.area (lower(name));

-- A postcode belongs to one area at most.
CREATE TABLE servicearea.area_postcode (
    postcode TEXT PRIMARY KEY CHECK (postcode ~ '^[0-9]{5}$'),
    area_id  UUID NOT NULL REFERENCES servicearea.area (id)
);
CREATE INDEX area_postcode_area ON servicearea.area_postcode (area_id);

-- How often a postcode without service was asked for: a count, with nothing about who asked.
CREATE TABLE servicearea.postcode_demand (
    postcode TEXT   PRIMARY KEY,
    requests BIGINT NOT NULL
);

CREATE TABLE servicearea.opening_request (
    id           UUID        PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES identity.user_account (id),
    postcode     TEXT        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT opening_request_once UNIQUE (user_id, postcode)
);
CREATE INDEX opening_request_postcode ON servicearea.opening_request (postcode);

CREATE SCHEMA customer;

-- The address of a week is the latest one that starts no later than that week, so a change after the lock leaves the
-- locked week alone.
CREATE TABLE customer.delivery_address (
    id                 UUID        PRIMARY KEY,
    user_id            UUID        NOT NULL REFERENCES identity.user_account (id),
    valid_from_week    DATE        NOT NULL,
    recipient_name     TEXT        NOT NULL,
    street             TEXT        NOT NULL,
    house_number       TEXT        NOT NULL,
    postcode           TEXT        NOT NULL,
    city               TEXT        NOT NULL,
    phone              TEXT        NOT NULL,
    instructions       TEXT        NOT NULL DEFAULT '',
    unattended_allowed BOOLEAN     NOT NULL,
    latitude           NUMERIC(9, 6),
    longitude          NUMERIC(9, 6),
    created_at         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL,
    version            BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT delivery_address_week UNIQUE (user_id, valid_from_week)
);
