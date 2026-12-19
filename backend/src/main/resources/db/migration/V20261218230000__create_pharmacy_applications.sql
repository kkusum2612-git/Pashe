
CREATE TABLE medicine_pharmacies (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    shop_name VARCHAR(120) NOT NULL,
    owner_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    phone_verified_at TIMESTAMPTZ,
    address VARCHAR(300) NOT NULL,
    latitude NUMERIC(9, 6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude NUMERIC(9, 6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    licence_number VARCHAR(100) NOT NULL,
    licence_image BYTEA NOT NULL,
    licence_content_type VARCHAR(20) NOT NULL CHECK (licence_content_type IN ('image/jpeg', 'image/png')),
    discount_percent NUMERIC(5, 2) NOT NULL CHECK (discount_percent BETWEEN 0 AND 100),
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')),
    review_reason VARCHAR(300),
    reviewed_by UUID REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_medicine_pharmacy_review ON medicine_pharmacies (status, updated_at);
