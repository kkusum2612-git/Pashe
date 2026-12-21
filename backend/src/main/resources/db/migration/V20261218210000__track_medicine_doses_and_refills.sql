
ALTER TABLE user_medicines ALTER COLUMN remaining_quantity TYPE NUMERIC(15, 6);

CREATE TABLE medicine_dose_logs (
    user_id UUID NOT NULL,
    event_id UUID NOT NULL,
    user_medicine_id UUID NOT NULL,
    log_date DATE NOT NULL,
    slot VARCHAR(10),
    outcome VARCHAR(12) NOT NULL CHECK (outcome IN ('TAKEN', 'TAKEN_LATE', 'SKIPPED')),
    skip_reason VARCHAR(20),
    scheduled_at TIMESTAMPTZ,
    recorded_at TIMESTAMPTZ NOT NULL,
    quantity NUMERIC(16, 6) NOT NULL CHECK (quantity > 0),
    logged_by UUID NOT NULL REFERENCES users(id),
    PRIMARY KEY (user_id, event_id),
    FOREIGN KEY (user_id, user_medicine_id) REFERENCES user_medicines(user_id, id) ON DELETE CASCADE,
    CHECK (slot IN ('MORNING', 'NOON', 'NIGHT', 'BEDTIME')),
    CHECK ((slot IS NULL) = (scheduled_at IS NULL)),
    CHECK ((outcome = 'SKIPPED') = (skip_reason IS NOT NULL)),
    CHECK (skip_reason IN ('FORGOT', 'SIDE_EFFECTS', 'RAN_OUT', 'DOCTOR_STOPPED', 'OTHER'))
);

CREATE UNIQUE INDEX uq_medicine_dose_log_slot
    ON medicine_dose_logs (user_id, user_medicine_id, log_date, slot) WHERE slot IS NOT NULL;

CREATE INDEX idx_medicine_dose_log_date ON medicine_dose_logs (user_id, log_date, recorded_at);

CREATE TABLE medicine_stock_additions (
    user_id UUID NOT NULL,
    event_id UUID NOT NULL,
    user_medicine_id UUID NOT NULL,
    quantity NUMERIC(12, 3) NOT NULL CHECK (quantity > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, event_id),
    FOREIGN KEY (user_id, user_medicine_id) REFERENCES user_medicines(user_id, id) ON DELETE CASCADE
);
