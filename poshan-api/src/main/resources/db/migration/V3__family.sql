-- Milestone 2, part 2: family groups (the tenants), their members and join links.
-- Additive: the previous release ignores these tables.
CREATE SCHEMA family;

CREATE TABLE family.family_group (
    id          UUID         PRIMARY KEY,
    name        TEXT         NOT NULL,
    description TEXT         NOT NULL DEFAULT '',
    created_by  UUID         NOT NULL REFERENCES identity.user_account (id),
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE family.family_membership (
    id              UUID        PRIMARY KEY,
    family_group_id UUID        NOT NULL REFERENCES family.family_group (id),
    user_id         UUID        NOT NULL REFERENCES identity.user_account (id),
    role            TEXT        NOT NULL CHECK (role IN ('FAMILY_ADMIN', 'FAMILY_MEMBER')),
    status          TEXT        NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED', 'REMOVED')),
    joined_at       TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0
);
-- One family per person in the pilot (ADR 0005 item 6); dropping this index lifts the limit.
CREATE UNIQUE INDEX family_membership_one_active_family ON family.family_membership (user_id) WHERE status = 'ACTIVE';
CREATE INDEX family_membership_family ON family.family_membership (family_group_id, status);

-- A join link. Only the SHA-256 of the token is stored; the link itself is shown once when created or
-- renewed. "Expired" is derived from expires_at, there is no status for it.
CREATE TABLE family.family_invitation (
    id              UUID        PRIMARY KEY,
    family_group_id UUID        NOT NULL REFERENCES family.family_group (id),
    role            TEXT        NOT NULL CHECK (role IN ('FAMILY_ADMIN', 'FAMILY_MEMBER')),
    label           TEXT        NOT NULL DEFAULT '',
    token_hash      TEXT        NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED')),
    expires_at      TIMESTAMPTZ NOT NULL,
    created_by      UUID        NOT NULL REFERENCES identity.user_account (id),
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    accepted_by     UUID        REFERENCES identity.user_account (id),
    accepted_at     TIMESTAMPTZ,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT family_invitation_token_hash_key UNIQUE (token_hash)
);
CREATE INDEX family_invitation_family ON family.family_invitation (family_group_id, status);
