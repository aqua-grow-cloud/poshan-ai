-- Commercial service, stage 1: checking partners before they get work, kitchens, staff invitations and the times a
-- delivery partner works. Additive: new tables, and nullable or defaulted columns on the membership.
CREATE TABLE partner.kitchen (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    name            TEXT        NOT NULL,
    street          TEXT        NOT NULL,
    house_number    TEXT        NOT NULL,
    postcode        TEXT        NOT NULL,
    city            TEXT        NOT NULL,
    phone           TEXT        NOT NULL,
    facilities      TEXT        NOT NULL DEFAULT '',
    area_id         UUID        NOT NULL REFERENCES servicearea.area (id),
    created_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX kitchen_organisation ON partner.kitchen (organisation_id);
CREATE INDEX kitchen_area ON partner.kitchen (area_id);

CREATE TABLE partner.kitchen_allergen (
    kitchen_id UUID NOT NULL REFERENCES partner.kitchen (id),
    allergen   TEXT NOT NULL,
    PRIMARY KEY (kitchen_id, allergen)
);

-- The one check a partner has to pass: per organisation for nutritionists and delivery, per kitchen for kitchens.
CREATE TABLE partner.verification (
    id                  UUID        PRIMARY KEY,
    organisation_id     UUID        NOT NULL REFERENCES partner.organisation (id),
    kitchen_id          UUID        REFERENCES partner.kitchen (id),
    type                TEXT        NOT NULL CHECK (type IN ('NUTRITIONIST', 'KITCHEN', 'DELIVERY')),
    status              TEXT        NOT NULL CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'MORE_NEEDED', 'APPROVED', 'REJECTED', 'SUSPENDED')),
    legal_name          TEXT,
    tax_number          TEXT,
    iban                TEXT,
    public_title        TEXT,
    qualification       TEXT,
    issuer              TEXT,
    vehicle             TEXT        CHECK (vehicle IN ('BICYCLE', 'MOTORCYCLE', 'CAR', 'VAN')),
    insulated_transport BOOLEAN     NOT NULL DEFAULT FALSE,
    reason              TEXT,
    decided_by          UUID        REFERENCES identity.user_account (id),
    decided_at          TIMESTAMPTZ,
    submitted_at        TIMESTAMPTZ,
    updated_at          TIMESTAMPTZ NOT NULL,
    version             BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT verification_kitchen CHECK ((type = 'KITCHEN') = (kitchen_id IS NOT NULL))
);
CREATE UNIQUE INDEX verification_one_per_kitchen ON partner.verification (kitchen_id) WHERE kitchen_id IS NOT NULL;
CREATE UNIQUE INDEX verification_one_per_organisation ON partner.verification (organisation_id) WHERE kitchen_id IS NULL;
CREATE INDEX verification_organisation ON partner.verification (organisation_id);
CREATE INDEX verification_status ON partner.verification (status, submitted_at);
CREATE INDEX verification_decided_by ON partner.verification (decided_by);

-- Organisations that exist already get their check too.
INSERT INTO partner.verification (id, organisation_id, type, status, updated_at)
SELECT gen_random_uuid(), id, type, 'DRAFT', now() FROM partner.organisation WHERE type <> 'KITCHEN';

CREATE TABLE partner.document (
    id              UUID        PRIMARY KEY,
    verification_id UUID        NOT NULL REFERENCES partner.verification (id),
    type            TEXT        NOT NULL CHECK (type IN (
        'QUALIFICATION', 'FOOD_BUSINESS_REGISTRATION', 'HYGIENE_PLAN', 'INSURANCE', 'STAFF_INSTRUCTION',
        'IDENTITY', 'DRIVING_LICENCE', 'COOLING_EQUIPMENT', 'OTHER')),
    file_name       TEXT        NOT NULL,
    content_type    TEXT        NOT NULL CHECK (content_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    content         BYTEA       NOT NULL,
    issued_on       DATE        NOT NULL,
    expires_on      DATE,
    uploaded_by     UUID        NOT NULL REFERENCES identity.user_account (id),
    uploaded_at     TIMESTAMPTZ NOT NULL,
    result          TEXT        CHECK (result IN ('PASSED', 'FAILED')),
    valid_until     DATE,
    checked_by      UUID        REFERENCES identity.user_account (id),
    checked_at      TIMESTAMPTZ,
    warned_days     INTEGER,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT document_checked CHECK ((result IS NULL) = (checked_by IS NULL)),
    CONSTRAINT document_passed_has_end CHECK (result IS DISTINCT FROM 'PASSED' OR valid_until IS NOT NULL)
);
CREATE INDEX document_verification ON partner.document (verification_id);
CREATE INDEX document_expiry ON partner.document (valid_until) WHERE result = 'PASSED';
CREATE INDEX document_uploaded_by ON partner.document (uploaded_by);
CREATE INDEX document_checked_by ON partner.document (checked_by);

ALTER TABLE partner.organisation_membership
    ADD COLUMN may_accept_work      BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN hygiene_confirmed_at TIMESTAMPTZ;

-- The kitchens a member of staff works in. Owners reach every kitchen of their organisation without a row here.
CREATE TABLE partner.membership_kitchen (
    membership_id UUID NOT NULL REFERENCES partner.organisation_membership (id),
    kitchen_id    UUID NOT NULL REFERENCES partner.kitchen (id),
    PRIMARY KEY (membership_id, kitchen_id)
);
CREATE INDEX membership_kitchen_kitchen ON partner.membership_kitchen (kitchen_id);

CREATE TABLE partner.organisation_invitation (
    id              UUID        PRIMARY KEY,
    organisation_id UUID        NOT NULL REFERENCES partner.organisation (id),
    email           TEXT        NOT NULL,
    role            TEXT        NOT NULL CHECK (role IN ('OWNER', 'STAFF')),
    may_accept_work BOOLEAN     NOT NULL,
    -- SHA-256 of the secret in the mail; null until the mail is sent.
    token_hash      TEXT        UNIQUE,
    status          TEXT        NOT NULL CHECK (status IN ('OPEN', 'ACCEPTED', 'REVOKED')),
    invited_by      UUID        NOT NULL REFERENCES identity.user_account (id),
    created_at      TIMESTAMPTZ NOT NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX organisation_invitation_organisation ON partner.organisation_invitation (organisation_id, status);
CREATE INDEX organisation_invitation_invited_by ON partner.organisation_invitation (invited_by);

CREATE TABLE partner.invitation_kitchen (
    invitation_id UUID NOT NULL REFERENCES partner.organisation_invitation (id),
    kitchen_id    UUID NOT NULL REFERENCES partner.kitchen (id),
    PRIMARY KEY (invitation_id, kitchen_id)
);
CREATE INDEX invitation_kitchen_kitchen ON partner.invitation_kitchen (kitchen_id);

-- When a delivery partner works: per area, window and weekday of the service day.
CREATE TABLE partner.courier_availability (
    organisation_id UUID NOT NULL REFERENCES partner.organisation (id),
    area_id         UUID NOT NULL REFERENCES servicearea.area (id),
    delivery_window TEXT NOT NULL CHECK (delivery_window IN ('EVENING_BEFORE', 'MORNING', 'MIDDAY')),
    weekday         TEXT NOT NULL CHECK (weekday IN (
        'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    PRIMARY KEY (organisation_id, area_id, delivery_window, weekday)
);
CREATE INDEX courier_availability_area ON partner.courier_availability (area_id, delivery_window, weekday);
