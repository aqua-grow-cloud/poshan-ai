-- Commercial service, stage 3: money. Charges, refunds and invoices. No card data is stored, only the reference the
-- payment provider gave us. Additive: the previous release ignores these tables.
CREATE SCHEMA payment;

CREATE TABLE payment.charge (
    id             UUID        PRIMARY KEY,
    -- What it is for: one service week of one subscription. Unique, so a week can never be charged twice.
    reference      UUID        NOT NULL,
    user_id        UUID        NOT NULL REFERENCES identity.user_account (id),
    amount_cents   INTEGER     NOT NULL CHECK (amount_cents > 0),
    refunded_cents INTEGER     NOT NULL DEFAULT 0 CHECK (refunded_cents >= 0),
    payment_method TEXT        NOT NULL,
    recipient      TEXT        NOT NULL,
    status         TEXT        NOT NULL CHECK (status IN (
        'NEW', 'IN_PROGRESS', 'ACTION_REQUIRED', 'DECLINED', 'CLOSING', 'SUCCEEDED', 'CLOSED')),
    attempts       INTEGER     NOT NULL DEFAULT 0,
    action_url     TEXT,
    created_at     TIMESTAMPTZ NOT NULL,
    paid_at        TIMESTAMPTZ,
    version        BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT charge_reference UNIQUE (reference),
    CONSTRAINT charge_refund_limit CHECK (refunded_cents <= amount_cents)
);
CREATE INDEX charge_user ON payment.charge (user_id);

CREATE TABLE payment.charge_line (
    charge_id    UUID          NOT NULL REFERENCES payment.charge (id),
    position     INTEGER       NOT NULL,
    description  TEXT          NOT NULL,
    amount_cents INTEGER       NOT NULL,
    tax_percent  NUMERIC(4, 2) NOT NULL,
    PRIMARY KEY (charge_id, position)
);

CREATE TABLE payment.refund (
    id           UUID        PRIMARY KEY,
    charge_id    UUID        NOT NULL REFERENCES payment.charge (id),
    -- What it is for: one meal, or the whole week.
    reference    UUID        NOT NULL,
    user_id      UUID        NOT NULL REFERENCES identity.user_account (id),
    amount_cents INTEGER     NOT NULL CHECK (amount_cents > 0),
    reason       TEXT        NOT NULL,
    status       TEXT        NOT NULL CHECK (status IN ('AWAITING_APPROVAL', 'PENDING', 'DONE', 'REFUSED')),
    requested_by UUID        REFERENCES identity.user_account (id),
    decided_by   UUID        REFERENCES identity.user_account (id),
    created_at   TIMESTAMPTZ NOT NULL,
    done_at      TIMESTAMPTZ,
    version      BIGINT      NOT NULL DEFAULT 0
);
CREATE TABLE payment.refund_line (
    refund_id    UUID          NOT NULL REFERENCES payment.refund (id),
    position     INTEGER       NOT NULL,
    description  TEXT          NOT NULL,
    amount_cents INTEGER       NOT NULL,
    tax_percent  NUMERIC(4, 2) NOT NULL,
    PRIMARY KEY (refund_id, position)
);
CREATE INDEX refund_charge ON payment.refund (charge_id);
CREATE INDEX refund_user ON payment.refund (user_id);
CREATE INDEX refund_status ON payment.refund (status, created_at);
CREATE INDEX refund_requested_by ON payment.refund (requested_by);
CREATE INDEX refund_decided_by ON payment.refund (decided_by);
-- Nothing is refunded twice.
CREATE UNIQUE INDEX refund_once ON payment.refund (reference) WHERE status <> 'REFUSED';

-- Invoice numbers have no gaps: the number is taken in the transaction that writes the invoice.
CREATE TABLE payment.invoice_counter (
    singleton   BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    last_number BIGINT  NOT NULL
);
INSERT INTO payment.invoice_counter (last_number) VALUES (0);

CREATE TABLE payment.invoice (
    id        UUID        PRIMARY KEY,
    number    BIGINT      NOT NULL,
    kind      TEXT        NOT NULL CHECK (kind IN ('INVOICE', 'CREDIT_NOTE')),
    user_id   UUID        NOT NULL REFERENCES identity.user_account (id),
    charge_id UUID        NOT NULL REFERENCES payment.charge (id),
    refund_id UUID        REFERENCES payment.refund (id),
    seller    TEXT        NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT invoice_number UNIQUE (number),
    CONSTRAINT invoice_refund UNIQUE (refund_id),
    CONSTRAINT invoice_kind_refund CHECK ((kind = 'CREDIT_NOTE') = (refund_id IS NOT NULL))
);
CREATE INDEX invoice_user ON payment.invoice (user_id);
CREATE UNIQUE INDEX invoice_charge ON payment.invoice (charge_id) WHERE kind = 'INVOICE';
