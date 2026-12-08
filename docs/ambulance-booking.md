
# FR-08 — Ambulance Booking and Dispatch

## Overview

The ambulance booking feature allows authenticated users
to request nearby verified ambulances based on their
pickup location, destination, equipment requirements,
and confirmed fare.

The system assigns the first eligible operator who
successfully accepts the booking.

## Architecture

Backend: Spring Boot, following MVC architecture.

- Model: JPA entities and booking lifecycle states
- Repository: Spring Data JPA
- Service: Matching, acceptance and booking business logic
- Controller: Authenticated REST endpoints
- Scheduler: Automatic rebroadcasting and expiration

Frontend: React and TypeScript.

Database: PostgreSQL with Flyway migrations.

## Database Tables

- ambulance_locations
- ambulance_bookings
- ambulance_booking_equipment
- ambulance_booking_offers
- ambulance_booking_events

## Booking Lifecycle

SEARCHING
  -> ASSIGNED
  -> ARRIVED
  -> IN_PROGRESS
  -> COMPLETED

Alternative terminal states:

- CANCELLED
- EXPIRED

## Ambulance Eligibility

An ambulance must:

- Be approved by an administrator.
- Be marked available by its operator.
- Have a recently reported location.
- Be within the current search radius.
- Contain all requested equipment and quantities.
- Have no existing active booking.
- Belong to an operator without an active booking.

## Broadcasting Policy

Default search rounds:

| Round | Radius | Response window |
|-------|--------|-----------------|
| 1     | 2 km   | 30 seconds      |
| 2     | 5 km   | 30 seconds      |
| 3     | 10 km  | 30 seconds      |

After the final unsuccessful round, the booking expires.

Search deadlines are persisted in PostgreSQL.

Declined offers are not repeated for the same ambulance
during subsequent rounds of that booking.

## Configuration

Default configurable properties:

- pashe.ambulance.booking.first-radius-km: 2
- pashe.ambulance.booking.second-radius-km: 5
- pashe.ambulance.booking.third-radius-km: 10
- pashe.ambulance.booking.broadcast-timeout-seconds: 30
- pashe.ambulance.booking.location-max-age-seconds: 300
- pashe.ambulance.booking.scheduler-delay-ms: 2000

## Concurrency Protection

The system uses pessimistic database locking and
PostgreSQL partial unique indexes to prevent:

- Multiple operators accepting the same booking.
- One ambulance receiving multiple active assignments.
- One operator receiving multiple active assignments.

Acceptance and competing offer resolution occur within
a single database transaction.

## API Endpoints

Base path: /api/v1/ambulance

### Patient

POST /bookings
GET /bookings/my
GET /bookings/{id}
POST /bookings/{id}/cancel

### Operator

GET /operator/offers
GET /operator/trips

POST /bookings/{id}/offers/{offerId}/accept
POST /bookings/{id}/offers/{offerId}/decline

POST /bookings/{id}/arrive
POST /bookings/{id}/start
POST /bookings/{id}/complete

PUT /operator/{ambulanceId}/location
GET /operator/{ambulanceId}/location

## Security

- Existing JWT authentication is reused.
- CSRF protection remains enabled.
- Operator actions require AMBULANCE_OPERATOR.
- Booking access is restricted to authorized participants.
- Operators can report locations only for owned vehicles.
- Fare confirmation is validated on the backend.

## Frontend

Patient functionality is integrated into Find an Ambulance.

Operator functionality is integrated into Ambulance
Workspace using two sections:

- Fleet management
- Booking and dispatch

Automatic updates use REST polling.

The shared LocationPicker supports map selection,
location search, GPS and manual coordinates.

## Automated Testing

BookingLifecycleTest: 8 tests
BookingDistanceCalculatorTest: 3 tests
BookingConcurrencyTest: 3 tests
BookingBroadcastServiceTest: 4 tests
BookingMatchingServiceTest: 1 test
BookingQueryServiceTest: 5 tests

Total booking-specific tests: 24.

## Known Limitations

- GPS reporting is foreground-only.
- Stopping GPS updates does not immediately revoke the
  last reported location.
- Live updates currently use REST polling.
- External notification delivery is not implemented.
- Booking submission idempotency requires further work.
- Fleet modifications during active trips require
  additional backend restrictions.
- Large-scale geographical matching requires optimization.

## Future Features

FR-09: Public tokenized ambulance tracking.

FR-10: Trip history, receipts and ratings.
