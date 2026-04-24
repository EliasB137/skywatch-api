ALTER TABLE routes ADD COLUMN created_by UUID REFERENCES users(id);

ALTER TABLE routes DROP CONSTRAINT uq_route;

ALTER TABLE routes ADD CONSTRAINT uq_route UNIQUE (
    origin, destination, cabin_class, currency, trip_type,
    departure_date_from, departure_date_to,
    return_date_from, return_date_to,
    min_stay_days, max_stay_days, max_transfers,
    created_by
);
