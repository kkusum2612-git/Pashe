
CREATE TABLE medicine_urgent_requests (
    id UUID PRIMARY KEY,
    patient_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    prescription_id UUID,
    latitude NUMERIC(9, 6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude NUMERIC(9, 6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    status VARCHAR(12) NOT NULL CHECK (status IN ('OPEN', 'RESERVED', 'COLLECTED', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    radius_km SMALLINT NOT NULL CHECK (radius_km IN (2, 5, 10, 20)),
    next_round_at TIMESTAMPTZ,
    pharmacy_id UUID REFERENCES medicine_pharmacies(id),
    hold_until TIMESTAMPTZ,
    collected_at TIMESTAMPTZ,
    UNIQUE (patient_id, id),
    FOREIGN KEY (patient_id, prescription_id) REFERENCES medicine_prescriptions(user_id, id),
    CHECK ((pharmacy_id IS NULL) = (hold_until IS NULL)),
    CHECK (status NOT IN ('RESERVED', 'COLLECTED', 'COMPLETED') OR pharmacy_id IS NOT NULL),
    CHECK (status NOT IN ('COLLECTED', 'COMPLETED') OR collected_at IS NOT NULL)
);

CREATE INDEX idx_urgent_patient ON medicine_urgent_requests (patient_id, created_at DESC);
CREATE INDEX idx_urgent_active ON medicine_urgent_requests (status, expires_at, next_round_at)
    WHERE status IN ('OPEN', 'RESERVED');

CREATE TABLE medicine_urgent_lines (
    request_id UUID NOT NULL,
    patient_id UUID NOT NULL,
    medicine_id UUID NOT NULL REFERENCES medicine_catalog(id),
    user_medicine_id UUID,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 500),
    allow_alternative BOOLEAN NOT NULL,
    PRIMARY KEY (request_id, medicine_id),
    FOREIGN KEY (patient_id, request_id) REFERENCES medicine_urgent_requests(patient_id, id) ON DELETE CASCADE,
    FOREIGN KEY (patient_id, user_medicine_id) REFERENCES user_medicines(user_id, id)
);

CREATE TABLE medicine_urgent_invites (
    request_id UUID NOT NULL REFERENCES medicine_urgent_requests(id) ON DELETE CASCADE,
    pharmacy_id UUID NOT NULL REFERENCES medicine_pharmacies(id),
    distance_km NUMERIC(7, 3) NOT NULL CHECK (distance_km >= 0),
    invited_at TIMESTAMPTZ NOT NULL,
    replied_at TIMESTAMPTZ,
    PRIMARY KEY (request_id, pharmacy_id)
);

CREATE INDEX idx_urgent_pharmacy_inbox ON medicine_urgent_invites (pharmacy_id, invited_at DESC);

CREATE TABLE medicine_urgent_replies (
    request_id UUID NOT NULL,
    pharmacy_id UUID NOT NULL,
    requested_id UUID NOT NULL,
    offered_id UUID REFERENCES medicine_catalog(id),
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 0 AND 500),
    estimated_price NUMERIC(12, 2),
    PRIMARY KEY (request_id, pharmacy_id, requested_id),
    FOREIGN KEY (request_id, pharmacy_id) REFERENCES medicine_urgent_invites(request_id, pharmacy_id) ON DELETE CASCADE,
    FOREIGN KEY (request_id, requested_id) REFERENCES medicine_urgent_lines(request_id, medicine_id) ON DELETE CASCADE,
    CHECK ((quantity = 0 AND offered_id IS NULL AND estimated_price IS NULL)
        OR (quantity > 0 AND offered_id IS NOT NULL AND estimated_price >= 0 AND estimated_price IS NOT NULL))
);

CREATE TABLE medicine_urgent_holds (
    request_id UUID NOT NULL,
    pharmacy_id UUID NOT NULL,
    medicine_id UUID NOT NULL REFERENCES medicine_catalog(id),
    until_at TIMESTAMPTZ NOT NULL,
    released_at TIMESTAMPTZ,
    collected_at TIMESTAMPTZ,
    PRIMARY KEY (request_id, medicine_id),
    FOREIGN KEY (request_id, pharmacy_id) REFERENCES medicine_urgent_invites(request_id, pharmacy_id) ON DELETE CASCADE
);

CREATE INDEX idx_urgent_hold_product ON medicine_urgent_holds (pharmacy_id, medicine_id);

CREATE TABLE medicine_urgent_purchases (
    request_id UUID NOT NULL,
    requested_id UUID NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 0 AND 500),
    restocked BOOLEAN NOT NULL,
    PRIMARY KEY (request_id, requested_id),
    FOREIGN KEY (request_id, requested_id) REFERENCES medicine_urgent_lines(request_id, medicine_id) ON DELETE CASCADE
);
