-- Money and settings per market (ADR 0015). The defaults keep the release before this one working.

-- Which country's money a charge is in. Its refunds and invoices follow it.
ALTER TABLE payment.charge
    ADD COLUMN market VARCHAR(2) NOT NULL DEFAULT 'DE' CHECK (market ~ '^[A-Z]{2}$');

-- A setting can be changed for one country. Null: for every country; never so for an amount of money.
ALTER TABLE settings.parameter_change
    ADD COLUMN market VARCHAR(2) CHECK (market ~ '^[A-Z]{2}$');

UPDATE settings.parameter_change AS change
SET market = area.market
FROM servicearea.area AS area
WHERE area.id = change.area_id;

UPDATE settings.parameter_change
SET market = 'DE'
WHERE market IS NULL AND parameter IN ('DELIVERY_FEE_CENTS', 'REFUND_SECOND_APPROVAL_CENTS');
