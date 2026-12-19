
ALTER TABLE medicine_pharmacies
    ADD COLUMN hours_override VARCHAR(8) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN override_until TIMESTAMPTZ,
    ADD COLUMN phone_verification_mode VARCHAR(4),
    ADD CONSTRAINT chk_pharmacy_override CHECK (
        (hours_override = 'NORMAL' AND override_until IS NULL) OR
        (hours_override = 'LATE' AND override_until IS NOT NULL) OR hours_override = 'CLOSED'
    ),
    ADD CONSTRAINT chk_pharmacy_phone_verification CHECK (
        (phone_verified_at IS NULL AND phone_verification_mode IS NULL) OR
        (phone_verified_at IS NOT NULL AND phone_verification_mode IS NOT NULL AND phone_verification_mode IN ('SMS', 'DEMO'))
    );

CREATE TABLE medicine_pharmacy_hours (
    pharmacy_id UUID NOT NULL REFERENCES medicine_pharmacies(id) ON DELETE CASCADE,
    weekday SMALLINT NOT NULL CHECK (weekday BETWEEN 1 AND 7),
    opens_at TIME NOT NULL,
    closes_at TIME NOT NULL,
    PRIMARY KEY (pharmacy_id, weekday),
    CHECK (opens_at <> closes_at)
);

CREATE TABLE medicine_pharmacy_stock (
    pharmacy_id UUID NOT NULL REFERENCES medicine_pharmacies(id) ON DELETE CASCADE,
    medicine_id UUID NOT NULL REFERENCES medicine_catalog(id),
    status VARCHAR(8) NOT NULL CHECK (status IN ('IN_STOCK', 'LOW', 'OUT')),
    price_override NUMERIC(12, 2) CHECK (price_override >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (pharmacy_id, medicine_id)
);

CREATE INDEX idx_pharmacy_stock_by_medicine ON medicine_pharmacy_stock(medicine_id, status, updated_at);

CREATE TABLE medicine_pharmacy_demo_codes (
    pharmacy_id UUID PRIMARY KEY REFERENCES medicine_pharmacies(id) ON DELETE CASCADE,
    phone VARCHAR(20) NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts SMALLINT NOT NULL DEFAULT 0
);
