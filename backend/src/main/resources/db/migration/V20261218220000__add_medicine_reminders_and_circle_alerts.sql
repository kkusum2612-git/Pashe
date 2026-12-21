
ALTER TABLE user_medicines ADD COLUMN alert_grace_minutes SMALLINT NOT NULL DEFAULT 60
    CHECK (alert_grace_minutes BETWEEN 30 AND 180);

CREATE TABLE medicine_sync_presence (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    confirmed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE medicine_circle_permissions (
    membership_id UUID PRIMARY KEY REFERENCES care_circle_memberships(id) ON DELETE CASCADE,
    share_enabled_at TIMESTAMPTZ,
    alerts_enabled_at TIMESTAMPTZ
);

CREATE TABLE medicine_circle_alerts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    user_medicine_id UUID NOT NULL,
    schedule_date DATE NOT NULL,
    slot VARCHAR(10) NOT NULL CHECK (slot IN ('MORNING', 'NOON', 'NIGHT', 'BEDTIME')),
    scheduled_at TIMESTAMPTZ NOT NULL,
    detected_at TIMESTAMPTZ NOT NULL,
    detection VARCHAR(8) NOT NULL CHECK (detection IN ('MISSED', 'UNKNOWN')),
    checking_by UUID REFERENCES users(id),
    UNIQUE (user_id, user_medicine_id, schedule_date, slot),
    FOREIGN KEY (user_id, user_medicine_id) REFERENCES user_medicines(user_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_medicine_circle_alerts_owner ON medicine_circle_alerts (user_id, detected_at DESC);
CREATE INDEX idx_medicine_critical_courses ON user_medicines (user_id, start_date)
    WHERE critical AND NOT as_needed;
