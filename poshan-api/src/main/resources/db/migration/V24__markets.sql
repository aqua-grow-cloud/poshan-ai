-- Two countries on one installation (ADR 0015): areas, partners and meals belong to one market for good. Everything so
-- far is German. The default keeps the previous release running, which does not know the columns.
ALTER TABLE servicearea.area ADD COLUMN market TEXT NOT NULL DEFAULT 'DE' CHECK (market ~ '^[A-Z]{2}$');
ALTER TABLE partner.organisation ADD COLUMN market TEXT NOT NULL DEFAULT 'DE' CHECK (market ~ '^[A-Z]{2}$');
ALTER TABLE offering.meal ADD COLUMN market TEXT NOT NULL DEFAULT 'DE' CHECK (market ~ '^[A-Z]{2}$');

-- What a postcode looks like depends on the market, so the exact form is checked in the code.
ALTER TABLE servicearea.area_postcode DROP CONSTRAINT area_postcode_postcode_check;
ALTER TABLE servicearea.area_postcode ADD CONSTRAINT area_postcode_form CHECK (postcode ~ '^[0-9A-Z][0-9A-Z -]{2,9}$');
