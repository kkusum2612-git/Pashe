-- The stage is the next radius to search; persisted deadlines survive restarts.
ALTER TABLE blood_requests
    ADD COLUMN matching_stage INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN matching_next_search_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD CONSTRAINT blood_matching_stage_nonnegative CHECK (matching_stage >= 0);

CREATE INDEX idx_blood_requests_matching_due
    ON blood_requests (matching_next_search_at, id)
    WHERE status = 'ACTIVE' AND hospital_latitude IS NOT NULL AND hospital_longitude IS NOT NULL;

CREATE TABLE blood_donor_alerts (
    request_id UUID NOT NULL REFERENCES blood_requests(id) ON DELETE CASCADE,
    donor_user_id UUID NOT NULL REFERENCES blood_donor_profiles(user_id) ON DELETE CASCADE,
    distance_km DOUBLE PRECISION NOT NULL CHECK (distance_km >= 0 AND distance_km <= 20100),
    notified_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (request_id, donor_user_id)
);

CREATE INDEX idx_blood_donor_alerts_donor ON blood_donor_alerts (donor_user_id, notified_at DESC);
