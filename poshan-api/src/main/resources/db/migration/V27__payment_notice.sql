-- Where customers have to be told before an automatic payment: the time we announced. Until it is known and has come,
-- the week is not charged. Empty where no notice is due.
ALTER TABLE ordering.service_week ADD COLUMN charge_from TIMESTAMPTZ;
