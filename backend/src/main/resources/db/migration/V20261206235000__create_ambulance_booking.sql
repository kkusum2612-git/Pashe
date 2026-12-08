
-- =============================================
-- FR-08: Ambulance Booking
-- =============================================

-- 1. Latest ambulance location

CREATE TABLE ambulance_locations (
    ambulance_id UUID PRIMARY KEY
        REFERENCES ambulance_profiles(id) ON DELETE CASCADE,

    latitude NUMERIC(10, 7) NOT NULL,
    longitude NUMERIC(10, 7) NOT NULL,

    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ambulance_location_latitude_check
        CHECK (latitude BETWEEN -90 AND 90),

    CONSTRAINT ambulance_location_longitude_check
        CHECK (longitude BETWEEN -180 AND 180)
);

CREATE INDEX ambulance_locations_updated_at_idx
    ON ambulance_locations(updated_at);


-- 2. Main ambulance booking

CREATE UNIQUE INDEX ambulance_profiles_id_operator_unique
    ON ambulance_profiles(id, operator_id);

CREATE TABLE ambulance_bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    requester_id UUID NOT NULL
        REFERENCES users(id) ON DELETE RESTRICT,

    assigned_ambulance_id UUID,
    assigned_operator_id UUID,

    pickup_address TEXT NOT NULL,
    pickup_latitude NUMERIC(10, 7) NOT NULL,
    pickup_longitude NUMERIC(10, 7) NOT NULL,

    destination_address TEXT NOT NULL,
    destination_latitude NUMERIC(10, 7) NOT NULL,
    destination_longitude NUMERIC(10, 7) NOT NULL,

    distance_km NUMERIC(12, 3) NOT NULL,
    base_fare NUMERIC(14, 2) NOT NULL,
    rate_per_km NUMERIC(14, 2) NOT NULL,
    distance_charge NUMERIC(14, 2) NOT NULL,
    total_fare NUMERIC(14, 2) NOT NULL,

    currency VARCHAR(3) NOT NULL DEFAULT 'BDT',

    status VARCHAR(20) NOT NULL DEFAULT 'SEARCHING',

    broadcast_round INTEGER NOT NULL DEFAULT 1,
    search_radius_km NUMERIC(8, 2) NOT NULL,
    next_broadcast_at TIMESTAMPTZ,

    assigned_at TIMESTAMPTZ,
    arrived_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,

    cancellation_reason TEXT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ambulance_booking_assignment_fk
        FOREIGN KEY (assigned_ambulance_id, assigned_operator_id)
        REFERENCES ambulance_profiles(id, operator_id)
        MATCH FULL ON DELETE RESTRICT,

    CONSTRAINT ambulance_booking_status_check
        CHECK (status IN (
            'SEARCHING',
            'ASSIGNED',
            'ARRIVED',
            'IN_PROGRESS',
            'COMPLETED',
            'CANCELLED',
            'EXPIRED'
        )),

    CONSTRAINT ambulance_booking_pickup_check
        CHECK (
            pickup_latitude BETWEEN -90 AND 90
            AND pickup_longitude BETWEEN -180 AND 180
        ),

    CONSTRAINT ambulance_booking_destination_check
        CHECK (
            destination_latitude BETWEEN -90 AND 90
            AND destination_longitude BETWEEN -180 AND 180
        ),

    CONSTRAINT ambulance_booking_address_check
        CHECK (
            length(btrim(pickup_address)) > 0
            AND length(btrim(destination_address)) > 0
        ),

    CONSTRAINT ambulance_booking_fare_check
        CHECK (
            distance_km >= 0
            AND base_fare >= 0
            AND rate_per_km >= 0
            AND distance_charge >= 0
            AND total_fare = base_fare + distance_charge
        ),

    CONSTRAINT ambulance_booking_broadcast_check
        CHECK (
            broadcast_round > 0
            AND search_radius_km > 0
        ),

    CONSTRAINT ambulance_booking_assignment_check
        CHECK (
            (status IN ('SEARCHING', 'EXPIRED')
                AND assigned_ambulance_id IS NULL)
            OR
            (status IN (
                'ASSIGNED', 'ARRIVED',
                'IN_PROGRESS', 'COMPLETED'
            ) AND assigned_ambulance_id IS NOT NULL)
            OR status = 'CANCELLED'
        ),

    CONSTRAINT ambulance_booking_deadline_check
        CHECK (
            (status = 'SEARCHING'
                AND next_broadcast_at IS NOT NULL)
            OR
            (status <> 'SEARCHING'
                AND next_broadcast_at IS NULL)
        )
);

CREATE INDEX ambulance_bookings_requester_idx
    ON ambulance_bookings(requester_id, created_at DESC);

CREATE INDEX ambulance_bookings_ambulance_idx
    ON ambulance_bookings(assigned_ambulance_id);

CREATE INDEX ambulance_bookings_operator_idx
    ON ambulance_bookings(assigned_operator_id);

CREATE INDEX ambulance_bookings_searching_idx
    ON ambulance_bookings(next_broadcast_at)
    WHERE status = 'SEARCHING';


-- Prevent a vehicle from having multiple active trips

CREATE UNIQUE INDEX ambulance_one_active_booking_idx
    ON ambulance_bookings(assigned_ambulance_id)
    WHERE status IN ('ASSIGNED', 'ARRIVED', 'IN_PROGRESS');


-- Prevent an operator from having multiple active trips

CREATE UNIQUE INDEX ambulance_operator_one_active_booking_idx
    ON ambulance_bookings(assigned_operator_id)
    WHERE status IN ('ASSIGNED', 'ARRIVED', 'IN_PROGRESS');


-- 3. Requested equipment

CREATE TABLE ambulance_booking_equipment (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    booking_id UUID NOT NULL
        REFERENCES ambulance_bookings(id) ON DELETE CASCADE,

    equipment_name VARCHAR(100) NOT NULL,
    quantity INTEGER NOT NULL DEFAULT 1,

    CONSTRAINT booking_equipment_quantity_check
        CHECK (quantity > 0),

    CONSTRAINT booking_equipment_name_check
        CHECK (length(btrim(equipment_name)) > 0)
);

CREATE UNIQUE INDEX booking_equipment_unique_idx
    ON ambulance_booking_equipment(
        booking_id,
        lower(btrim(equipment_name))
    );


-- 4. Booking offers sent to ambulances

CREATE TABLE ambulance_booking_offers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    booking_id UUID NOT NULL
        REFERENCES ambulance_bookings(id) ON DELETE CASCADE,

    ambulance_id UUID NOT NULL
        REFERENCES ambulance_profiles(id) ON DELETE RESTRICT,

    broadcast_round INTEGER NOT NULL,

    distance_from_pickup_km NUMERIC(12, 3) NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    offered_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,

    CONSTRAINT ambulance_offer_status_check
        CHECK (status IN (
            'PENDING',
            'ACCEPTED',
            'DECLINED',
            'EXPIRED',
            'WITHDRAWN'
        )),

    CONSTRAINT ambulance_offer_distance_check
        CHECK (distance_from_pickup_km >= 0),

    CONSTRAINT ambulance_offer_round_check
        CHECK (broadcast_round > 0),

    CONSTRAINT ambulance_offer_expiry_check
        CHECK (expires_at > offered_at),

    CONSTRAINT ambulance_offer_resolution_check
        CHECK (
            (status = 'PENDING' AND resolved_at IS NULL)
            OR
            (status <> 'PENDING' AND resolved_at IS NOT NULL)
        ),

    CONSTRAINT ambulance_offer_unique
        UNIQUE (booking_id, ambulance_id, broadcast_round)
);

CREATE INDEX ambulance_offers_inbox_idx
    ON ambulance_booking_offers(ambulance_id, status, expires_at);

CREATE INDEX ambulance_offers_booking_idx
    ON ambulance_booking_offers(booking_id, status);


-- Only one accepted offer per booking

CREATE UNIQUE INDEX ambulance_one_accepted_offer_idx
    ON ambulance_booking_offers(booking_id)
    WHERE status = 'ACCEPTED';


-- 5. Booking activity timeline

CREATE TABLE ambulance_booking_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    booking_id UUID NOT NULL
        REFERENCES ambulance_bookings(id) ON DELETE CASCADE,

    actor_id UUID
        REFERENCES users(id) ON DELETE SET NULL,

    event_type VARCHAR(50) NOT NULL,
    description TEXT NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ambulance_event_type_check
        CHECK (length(btrim(event_type)) > 0)
);

CREATE INDEX ambulance_booking_events_booking_idx
    ON ambulance_booking_events(booking_id, created_at);
