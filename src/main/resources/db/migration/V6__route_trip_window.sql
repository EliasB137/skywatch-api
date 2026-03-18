ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS departure_date_from date;

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS departure_date_to date;

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS max_transfers integer;

UPDATE routes
SET departure_date_from = to_date(departure_month || '-01', 'YYYY-MM-DD')
WHERE departure_date_from IS NULL;

UPDATE routes
SET departure_date_to = (to_date(departure_month || '-01', 'YYYY-MM-DD') + interval '1 month - 1 day')::date
WHERE departure_date_to IS NULL;

ALTER TABLE routes
    ALTER COLUMN departure_date_from SET NOT NULL;

ALTER TABLE routes
    ALTER COLUMN departure_date_to SET NOT NULL;

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS uq_route;

ALTER TABLE routes
    ADD CONSTRAINT uq_route UNIQUE (origin, destination, cabin_class, currency, departure_date_from, departure_date_to);

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_departure_window;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_departure_window
        CHECK (departure_date_from <= departure_date_to);

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_departure_window_same_month;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_departure_window_same_month
        CHECK (date_trunc('month', departure_date_from) = date_trunc('month', departure_date_to));

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_max_transfers_non_negative;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_max_transfers_non_negative
        CHECK (max_transfers IS NULL OR max_transfers >= 0);
