CREATE TABLE ambulance_tracking_links (
    booking_id UUID PRIMARY KEY REFERENCES ambulance_bookings(id) ON DELETE CASCADE,
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL
);
