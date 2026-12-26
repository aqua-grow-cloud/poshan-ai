-- Tax, seller and invoice numbers per market (ADR 0015). The defaults keep the release before this one working.

-- The state something is delivered to, where addresses have one. It decides which taxes an invoice names.
ALTER TABLE payment.charge ADD COLUMN region TEXT;

-- Everything an invoice says is kept as it was on the day of issue. Numbers count within a series: a market and its
-- tax year. The invoices from before have the empty series. payment.invoice_counter is only for the release before.
ALTER TABLE payment.invoice
    ADD COLUMN series       TEXT NOT NULL DEFAULT '',
    ADD COLUMN tax_shares   TEXT NOT NULL DEFAULT 'VAT',
    ADD COLUMN place        TEXT,
    ADD COLUMN service_code TEXT,
    ADD COLUMN note         TEXT,
    DROP CONSTRAINT invoice_number,
    ADD CONSTRAINT invoice_number UNIQUE (series, number);

CREATE TABLE payment.invoice_series (
    series      TEXT   PRIMARY KEY,
    last_number BIGINT NOT NULL
);

-- A partner's number for the tax on sales, in markets that have one of its own (GSTIN in India).
ALTER TABLE partner.verification ADD COLUMN sales_tax_number TEXT;
