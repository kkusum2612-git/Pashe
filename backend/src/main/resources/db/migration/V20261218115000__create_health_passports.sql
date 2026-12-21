CREATE TABLE health_passports (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    blood_group VARCHAR(7) NOT NULL CHECK (blood_group IN ('A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-', 'UNKNOWN')),
    allergies VARCHAR(2000) NOT NULL DEFAULT '',
    medical_conditions VARCHAR(2000) NOT NULL DEFAULT '',
    current_medicines VARCHAR(2000) NOT NULL DEFAULT '',
    emergency_contacts VARCHAR(1000) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE health_passport_tokens (
    user_id UUID PRIMARY KEY REFERENCES health_passports(user_id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
