CREATE TABLE guardian_locations (
 user_id UUID PRIMARY KEY REFERENCES users(id), latitude DOUBLE PRECISION NOT NULL CHECK(latitude BETWEEN -90 AND 90),
 longitude DOUBLE PRECISION NOT NULL CHECK(longitude BETWEEN -180 AND 180), accuracy DOUBLE PRECISION NOT NULL CHECK(accuracy BETWEEN 0 AND 10000),
 observed_at TIMESTAMPTZ NOT NULL, received_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE guardian_preferences (
 user_id UUID PRIMARY KEY REFERENCES users(id), nearby_opt_in BOOLEAN NOT NULL DEFAULT FALSE,
 email_alerts BOOLEAN NOT NULL DEFAULT FALSE, updated_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE sos_incidents (
 id UUID PRIMARY KEY, care_recipient_id UUID NOT NULL REFERENCES users(id), triggered_by_user_id UUID REFERENCES users(id),
 trigger_type VARCHAR(24) NOT NULL CHECK(trigger_type IN ('SELF','REMOTE','MISSED_CHECK_IN')),
 state VARCHAR(16) NOT NULL CHECK(state IN ('OPEN','CLAIMED','RESOLVED')), opened_at TIMESTAMPTZ NOT NULL,
 assigned_responder_id UUID REFERENCES users(id), resolved_at TIMESTAMPTZ, resolution_reason VARCHAR(500),
 pickup_address VARCHAR(300), passport_summary JSONB,
 stage VARCHAR(24) NOT NULL DEFAULT 'GUARDIANS' CHECK(stage IN ('GUARDIANS','NEIGHBORS_500M','NEIGHBORS_1KM','FALLBACK')),
 escalation_deadline TIMESTAMPTZ,
 CHECK(state <> 'CLAIMED' OR assigned_responder_id IS NOT NULL), CHECK(state <> 'OPEN' OR assigned_responder_id IS NULL)
);
CREATE UNIQUE INDEX sos_one_active ON sos_incidents(care_recipient_id) WHERE state IN ('OPEN','CLAIMED');
CREATE INDEX sos_due ON sos_incidents(escalation_deadline) WHERE state='OPEN';
CREATE TABLE sos_requests (
 id UUID PRIMARY KEY, care_recipient_id UUID NOT NULL REFERENCES users(id), initiated_by UUID NOT NULL REFERENCES users(id),
 status VARCHAR(16) NOT NULL CHECK(status IN ('COUNTDOWN','CANCELED','ACTIVATED')), created_at TIMESTAMPTZ NOT NULL,
 activation_deadline TIMESTAMPTZ NOT NULL, canceled_at TIMESTAMPTZ, activated_incident_id UUID REFERENCES sos_incidents(id),
 idempotency_key UUID NOT NULL, pickup_address VARCHAR(300), UNIQUE(care_recipient_id,idempotency_key)
);
CREATE UNIQUE INDEX sos_one_countdown ON sos_requests(care_recipient_id) WHERE status='COUNTDOWN';
CREATE INDEX sos_request_due ON sos_requests(activation_deadline) WHERE status='COUNTDOWN';
CREATE TABLE sos_request_events (
 id UUID PRIMARY KEY, request_id UUID NOT NULL REFERENCES sos_requests(id), kind VARCHAR(32) NOT NULL, occurred_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE sos_timeline (
 sequence BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, incident_id UUID NOT NULL REFERENCES sos_incidents(id),
 actor_id UUID REFERENCES users(id), kind VARCHAR(48) NOT NULL, occurred_at TIMESTAMPTZ NOT NULL, event_key VARCHAR(180) UNIQUE
);
CREATE INDEX sos_timeline_incident ON sos_timeline(incident_id,sequence);
CREATE TABLE sos_alerts (
 id UUID PRIMARY KEY, incident_id UUID NOT NULL REFERENCES sos_incidents(id), recipient_id UUID NOT NULL REFERENCES users(id),
 stage VARCHAR(24) NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','DECLINED')),
 created_at TIMESTAMPTZ NOT NULL, responded_at TIMESTAMPTZ, UNIQUE(incident_id,recipient_id)
);
CREATE INDEX sos_alert_recipient ON sos_alerts(recipient_id,created_at);
CREATE TABLE notification_outbox (
 id UUID PRIMARY KEY, recipient_id UUID NOT NULL REFERENCES users(id), incident_id UUID NOT NULL REFERENCES sos_incidents(id),
 kind VARCHAR(48) NOT NULL, created_at TIMESTAMPTZ NOT NULL, read_at TIMESTAMPTZ,
 email_requested BOOLEAN NOT NULL DEFAULT FALSE,
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','SENDING','SENT','FAILED')),
 attempts INTEGER NOT NULL DEFAULT 0, next_attempt_at TIMESTAMPTZ NOT NULL, lease_until TIMESTAMPTZ,
 dedupe_key VARCHAR(180) NOT NULL UNIQUE
);
CREATE INDEX notification_inbox ON notification_outbox(recipient_id,created_at);
CREATE INDEX notification_due ON notification_outbox(next_attempt_at) WHERE status IN ('PENDING','SENDING');
