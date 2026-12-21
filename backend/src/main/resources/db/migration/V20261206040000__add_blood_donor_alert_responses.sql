ALTER TABLE blood_donor_alerts
    ADD COLUMN response_status VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN responded_at TIMESTAMP WITH TIME ZONE,
    ADD CONSTRAINT blood_alert_response_valid CHECK (
        (response_status = 'PENDING' AND responded_at IS NULL) OR
        (response_status IN ('ACCEPTED', 'DECLINED') AND responded_at IS NOT NULL)
    );
