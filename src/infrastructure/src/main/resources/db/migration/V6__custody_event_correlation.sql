-- Permite seguir un evento desde el webhook hasta su procesamiento asíncrono.
ALTER TABLE custody_events ADD COLUMN correlation_id VARCHAR(64) NOT NULL;
