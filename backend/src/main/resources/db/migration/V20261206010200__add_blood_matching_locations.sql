ALTER TABLE blood_donor_profiles
    ADD COLUMN latitude DOUBLE PRECISION,
    ADD COLUMN longitude DOUBLE PRECISION,

    ADD CONSTRAINT donor_coordinates_valid CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR
        (
            latitude IS NOT NULL
            AND longitude IS NOT NULL
            AND latitude BETWEEN -90 AND 90
            AND longitude BETWEEN -180 AND 180
        )
    );

ALTER TABLE blood_requests
    ADD COLUMN hospital_latitude DOUBLE PRECISION,
    ADD COLUMN hospital_longitude DOUBLE PRECISION,

    ADD CONSTRAINT hospital_coordinates_valid CHECK (
        (
            hospital_latitude IS NULL
            AND hospital_longitude IS NULL
        )
        OR
        (
            hospital_latitude IS NOT NULL
            AND hospital_longitude IS NOT NULL
            AND hospital_latitude BETWEEN -90 AND 90
            AND hospital_longitude BETWEEN -180 AND 180
        )
    );
