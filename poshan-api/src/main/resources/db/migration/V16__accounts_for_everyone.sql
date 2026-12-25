-- Commercial service, stage 1: public sign-up with a verified email, split staff permissions, and the mail log.
-- Additive: the previous release ignores the new tables and the new nullable columns.
ALTER TABLE identity.user_account ADD COLUMN email_verified_at TIMESTAMPTZ;

ALTER TABLE identity.consent_record DROP CONSTRAINT consent_record_type_check;
ALTER TABLE identity.consent_record ADD CONSTRAINT consent_record_type_check CHECK (type IN (
    'NO_ALLERGY_DECLARATION', 'HEALTH_DATA', 'CUSTOMER_TERMS', 'PARTNER_TERMS', 'ADULT_DECLARATION', 'MARKETING'));

-- A verification link. Only the SHA-256 of its secret is stored; the secret exists only in the email.
CREATE TABLE identity.email_verification (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES identity.user_account (id),
    token_hash TEXT        NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT email_verification_token_hash_key UNIQUE (token_hash)
);
CREATE INDEX email_verification_user ON identity.email_verification (user_id, created_at);

-- What a member of the platform's staff may do. Nobody holds a permission by default, the operator included.
CREATE TABLE identity.staff_permission (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES identity.user_account (id),
    permission TEXT        NOT NULL CHECK (permission IN (
        'OPERATIONS', 'CONTENT_REVIEW', 'FINANCE', 'SUPPORT', 'CONFIGURATION', 'RECALL', 'AUDIT')),
    granted_by UUID        NOT NULL REFERENCES identity.user_account (id),
    granted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT staff_permission_user_permission_key UNIQUE (user_id, permission)
);

ALTER TABLE audit.audit_event ADD COLUMN organisation_id UUID;
CREATE INDEX audit_event_target ON audit.audit_event (target_id, occurred_at);
CREATE INDEX audit_event_actor ON audit.audit_event (actor_user_id, occurred_at);
CREATE INDEX audit_event_occurred ON audit.audit_event (occurred_at);

CREATE SCHEMA notification;
-- One row per message, so an event that arrives twice sends one mail. The text is never stored: it can hold a secret link.
CREATE TABLE notification.message (
    id                UUID        PRIMARY KEY,
    event_key         TEXT        NOT NULL,
    template          TEXT        NOT NULL,
    recipient_user_id UUID        NOT NULL REFERENCES identity.user_account (id),
    created_at        TIMESTAMPTZ NOT NULL,
    sent_at           TIMESTAMPTZ,
    CONSTRAINT message_once UNIQUE (event_key, template, recipient_user_id)
);
CREATE INDEX message_recipient ON notification.message (recipient_user_id, created_at);
