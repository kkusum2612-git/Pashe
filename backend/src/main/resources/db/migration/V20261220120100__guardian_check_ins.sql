CREATE TABLE check_in_schedules (
 id UUID PRIMARY KEY, user_id UUID NOT NULL REFERENCES users(id), enabled BOOLEAN NOT NULL,
 local_time TIME NOT NULL, timezone VARCHAR(80) NOT NULL, grace_minutes INTEGER NOT NULL CHECK(grace_minutes BETWEEN 1 AND 120),
 next_date DATE NOT NULL, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX check_in_enabled_user ON check_in_schedules(user_id) WHERE enabled;
CREATE INDEX check_in_schedule_due ON check_in_schedules(next_date) WHERE enabled;
CREATE TABLE check_in_occurrences (
 id UUID PRIMARY KEY, schedule_id UUID NOT NULL REFERENCES check_in_schedules(id), user_id UUID NOT NULL REFERENCES users(id),
 local_date DATE NOT NULL, opens_at TIMESTAMPTZ NOT NULL, due_at TIMESTAMPTZ NOT NULL, deadline_at TIMESTAMPTZ NOT NULL,
 state VARCHAR(16) NOT NULL CHECK(state IN ('PENDING','CHECKED_IN','MISSED','CANCELED')),
 completed_at TIMESTAMPTZ, incident_id UUID REFERENCES sos_incidents(id), UNIQUE(schedule_id,local_date),
 CHECK(opens_at<=due_at AND due_at<deadline_at)
);
CREATE INDEX check_in_user_history ON check_in_occurrences(user_id,due_at);
CREATE INDEX check_in_due ON check_in_occurrences(deadline_at) WHERE state='PENDING';
