-- A confirmed donation cannot be erased by editing the donor profile.
ALTER TABLE blood_donor_profiles
    ADD COLUMN last_confirmed_donation_date DATE,
    ADD CONSTRAINT blood_donor_confirmed_date_floor CHECK (
        last_confirmed_donation_date IS NULL OR
        (last_donation_date IS NOT NULL AND last_donation_date >= last_confirmed_donation_date)
    );

-- One potential unit per accepted alert, consistent with FR-13 matching.
CREATE TABLE blood_donation_records (
    id UUID PRIMARY KEY,
    request_id UUID NOT NULL,
    donor_user_id UUID NOT NULL,
    confirmation_code UUID NOT NULL UNIQUE,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    confirmed_at TIMESTAMPTZ,
    donation_date DATE,
    donor_name VARCHAR(100),
    donor_blood_group VARCHAR(3),
    hospital_name VARCHAR(200),
    CONSTRAINT blood_donation_one_per_alert UNIQUE (request_id, donor_user_id),
    CONSTRAINT blood_donation_alert_fk FOREIGN KEY (request_id, donor_user_id)
        REFERENCES blood_donor_alerts(request_id, donor_user_id),
    CONSTRAINT blood_donation_confirmation_fields CHECK (
        (confirmed_at IS NULL AND donation_date IS NULL AND donor_name IS NULL
            AND donor_blood_group IS NULL AND hospital_name IS NULL) OR
        (confirmed_at IS NOT NULL AND donation_date IS NOT NULL AND donor_name IS NOT NULL
            AND donor_blood_group IS NOT NULL AND hospital_name IS NOT NULL)
    )
);
CREATE INDEX idx_blood_donation_history ON blood_donation_records(donor_user_id, confirmed_at DESC)
    WHERE confirmed_at IS NOT NULL;
