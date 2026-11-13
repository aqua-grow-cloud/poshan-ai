-- Milestone 2, part 1: user accounts, consent records and the audit log.
-- Family tables arrive in V3. Everything here is additive: the previous release ignores these tables.
CREATE SCHEMA identity;
CREATE SCHEMA audit;

CREATE TABLE identity.user_account (
    id                   UUID        PRIMARY KEY,
    -- The id the sign-in system knows this person by. Stable for the person's lifetime; the domain never names the provider.
    login_id             TEXT        NOT NULL,
    email                TEXT        NOT NULL,
    display_name         TEXT        NOT NULL,
    status               TEXT        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    is_platform_operator BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    version              BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT user_account_login_id_key UNIQUE (login_id)
);
CREATE UNIQUE INDEX user_account_email_key ON identity.user_account (lower(email));

-- Append-only: a withdrawal sets withdrawn_at, rows are never deleted by the application.
CREATE TABLE identity.consent_record (
    id           UUID        PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES identity.user_account (id),
    type         TEXT        NOT NULL CHECK (type IN ('NO_ALLERGY_DECLARATION', 'HEALTH_DATA')),
    text_version TEXT        NOT NULL,
    granted_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    withdrawn_at TIMESTAMPTZ
);
CREATE INDEX consent_record_user_type ON identity.consent_record (user_id, type);

-- Insert-only. The trigger makes the log tamper-evident even for the application's own database role.
-- Metadata never holds tokens, passwords or nutrition values.
CREATE TABLE audit.audit_event (
    id              UUID        PRIMARY KEY,
    actor_user_id   UUID,
    family_group_id UUID,
    action          TEXT        NOT NULL,
    target_type     TEXT        NOT NULL,
    target_id       UUID,
    occurred_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    metadata        JSONB       NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX audit_event_family ON audit.audit_event (family_group_id, occurred_at);

CREATE FUNCTION audit.reject_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit.audit_event is insert-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_event_insert_only
    BEFORE UPDATE OR DELETE ON audit.audit_event
    FOR EACH ROW EXECUTE FUNCTION audit.reject_change();
