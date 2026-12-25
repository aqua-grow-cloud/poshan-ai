-- Commercial service, stage 0 (ADR 0014): partner organisations, the tenants of the commercial service.
-- Verification (stage 1) adds its own columns. Additive: the previous release ignores these tables.
CREATE SCHEMA partner;

CREATE TABLE partner.organisation (
    id         UUID        PRIMARY KEY,
    type       TEXT        NOT NULL CHECK (type IN ('NUTRITIONIST', 'KITCHEN', 'DELIVERY')),
    name       TEXT        NOT NULL,
    created_by UUID        NOT NULL REFERENCES identity.user_account (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX organisation_created_by ON partner.organisation (created_by);

CREATE TABLE partner.organisation_membership (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    user_id         UUID        NOT NULL REFERENCES identity.user_account (id),
    role            TEXT        NOT NULL CHECK (role IN ('OWNER', 'STAFF')),
    status          TEXT        NOT NULL CHECK (status IN ('ACTIVE', 'REMOVED')),
    joined_at       TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
-- A person may work for several organisations, but only once in each.
CREATE UNIQUE INDEX organisation_membership_one_active
    ON partner.organisation_membership (organisation_id, user_id) WHERE status = 'ACTIVE';
CREATE INDEX organisation_membership_user ON partner.organisation_membership (user_id, status);
