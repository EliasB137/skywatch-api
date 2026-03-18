ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS trip_type varchar(20);

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS return_date_from date;

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS return_date_to date;

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS min_stay_days integer;

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS max_stay_days integer;

UPDATE routes
SET trip_type = 'ONE_WAY'
WHERE trip_type IS NULL;

ALTER TABLE routes
    ALTER COLUMN trip_type SET NOT NULL;

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS uq_route;

ALTER TABLE routes
    ADD CONSTRAINT uq_route UNIQUE (
        origin, destination, cabin_class, currency, trip_type,
        departure_date_from, departure_date_to,
        return_date_from, return_date_to,
        min_stay_days, max_stay_days,
        max_transfers
    );

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_return_window;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_return_window
        CHECK (
            return_date_from IS NULL
            OR return_date_to IS NULL
            OR return_date_from <= return_date_to
        );

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_trip_type_fields;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_trip_type_fields
        CHECK (
            (trip_type = 'ONE_WAY'
                AND return_date_from IS NULL
                AND return_date_to IS NULL
                AND min_stay_days IS NULL
                AND max_stay_days IS NULL)
            OR
            (trip_type = 'ROUND_TRIP'
                AND return_date_from IS NOT NULL
                AND return_date_to IS NOT NULL)
        );

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_stay_days_range;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_stay_days_range
        CHECK (
            (min_stay_days IS NULL AND max_stay_days IS NULL)
            OR (min_stay_days IS NOT NULL AND max_stay_days IS NOT NULL AND min_stay_days <= max_stay_days)
        );

ALTER TABLE routes
    DROP CONSTRAINT IF EXISTS chk_route_return_not_before_departure;

ALTER TABLE routes
    ADD CONSTRAINT chk_route_return_not_before_departure
        CHECK (
            return_date_to IS NULL
            OR return_date_to >= departure_date_from
        );
