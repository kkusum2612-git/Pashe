ALTER TABLE ambulance_bookings ADD COLUMN trip_rating SMALLINT,
    ADD CONSTRAINT ambulance_completed_rating_check
    CHECK (trip_rating IS NULL OR (status = 'COMPLETED' AND trip_rating BETWEEN 1 AND 5));
