-- Addresses, postcodes and bank accounts by the rules of each country (ADR 0015). Everything so far is German unless it
-- has a six-digit Indian postcode. The defaults keep the release before this one working.

ALTER TABLE customer.delivery_address
    ADD COLUMN market TEXT NOT NULL DEFAULT 'DE' CHECK (market ~ '^[A-Z]{2}$'),
    ADD COLUMN region TEXT;
UPDATE customer.delivery_address SET market = 'IN' WHERE postcode ~ '^[1-9][0-9]{5}$';

ALTER TABLE partner.kitchen ADD COLUMN region TEXT;

-- Where a partner is paid: an IBAN, or an account number with the code of the bank's branch.
ALTER TABLE partner.verification
    ADD COLUMN account_number TEXT,
    ADD COLUMN bank_code TEXT;

-- The same postcode can exist in several countries. The two-column foreign key keeps an area's postcodes in its market.
ALTER TABLE servicearea.area ADD CONSTRAINT area_market_key UNIQUE (id, market);
ALTER TABLE servicearea.area_postcode ADD COLUMN market TEXT NOT NULL DEFAULT 'DE';
UPDATE servicearea.area_postcode AS postcode
SET market = area.market
FROM servicearea.area AS area
WHERE area.id = postcode.area_id;
ALTER TABLE servicearea.area_postcode
    DROP CONSTRAINT area_postcode_pkey,
    DROP CONSTRAINT area_postcode_area_id_fkey,
    ADD CONSTRAINT area_postcode_pkey PRIMARY KEY (market, postcode),
    ADD CONSTRAINT area_postcode_area_fkey FOREIGN KEY (area_id, market) REFERENCES servicearea.area (id, market);

ALTER TABLE servicearea.opening_request ADD COLUMN market TEXT NOT NULL DEFAULT 'DE' CHECK (market ~ '^[A-Z]{2}$');
UPDATE servicearea.opening_request SET market = 'IN' WHERE postcode ~ '^[1-9][0-9]{5}$';
ALTER TABLE servicearea.opening_request
    DROP CONSTRAINT opening_request_once,
    ADD CONSTRAINT opening_request_once UNIQUE (user_id, market, postcode);

-- Takes the place of postcode_demand, whose key has no room for a country. The release before still counts there, so
-- the old table is dropped by a later migration.
CREATE TABLE servicearea.postcode_interest (
    market   TEXT   NOT NULL CHECK (market ~ '^[A-Z]{2}$'),
    postcode TEXT   NOT NULL,
    requests BIGINT NOT NULL,
    PRIMARY KEY (market, postcode)
);
INSERT INTO servicearea.postcode_interest (market, postcode, requests)
SELECT CASE WHEN postcode ~ '^[1-9][0-9]{5}$' THEN 'IN' ELSE 'DE' END, postcode, requests
FROM servicearea.postcode_demand;
