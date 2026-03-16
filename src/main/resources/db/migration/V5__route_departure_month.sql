ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS departure_month char(7);

UPDATE routes
SET departure_month = to_char(
        (date_trunc('month', now() AT TIME ZONE 'UTC') + interval '1 month')::date,
        'YYYY-MM'
    )
WHERE departure_month IS NULL;

ALTER TABLE routes
    ALTER COLUMN departure_month SET NOT NULL;

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS uq_route;

ALTER TABLE routes
    ADD CONSTRAINT uq_route UNIQUE (origin, destination, cabin_class, currency, departure_month);

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_departure_month_format;

ALTER TABLE routes
    ADD CONSTRAINT chk_departure_month_format
        CHECK (departure_month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$');
