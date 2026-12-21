# Guardian SOS

Implementation is on `sos`, based on synchronized `develop` including blood-donor profiles, ambulance profiles and the shared application layout (`a75709a`). Existing authentication and profile behavior are retained. Guardian SOS is linked from the landing page, shared sidebar and dashboard; the team's language controls remain available. This is a course prototype, not an emergency dispatch service. Call Bangladesh 999 directly when emergency services are needed.

## Delivery checkpoints

1. Care Circle: two-party consent, relationship lifecycle and record-level access.
2. Self SOS: durable ten-second countdown, optional location, incident and notification foundation.
3. Remote SOS: active guardian only, recipient location and actual actor recorded.
4. Daily check-in: timezone-aware persisted occurrences, grace period and restart catch-up.
5. Escalation: guardians, opted-in nearby users within 500 m then 1 km, atomic first response, fallback and timeline.

## Care Circle

Migration `V20261118000100` follows the timestamped donor migration already on develop. It adds membership and consent history tables with restrictive foreign keys so deleting an account cannot silently erase care history. A partial unique index permits only one pending/active relationship per pair. Each recipient's relationship mutations share a transaction-scoped advisory lock.

Routes under `/api/v1/guardian/care-circle`:

- GET `?page=0`: incoming/outgoing records, 50 per page; no public directory.
- POST `/invitations`: `{email, relationshipType: "GUARDIAN" | "TRUSTED_NEIGHBOR", consent: true}`; generic 202 for eligible or unknown email, self-invite 400 and duplicate pair 409.
- POST `/invitations/{id}/accept`, `/decline`, `/cancel` and `/memberships/{id}/revoke`: invitee accepts/declines, recipient cancels, either side revokes an active relationship. Actor comes from authenticated principal.

Guardian and trusted-neighbor permissions are relationship types, not account roles. Only verified/enabled accounts are eligible. Removing a relationship removes future guardian permission immediately. React route: `#/guardian/care-circle`. API mutations retain the existing JWT/CSRF client.

## Run and try it

For account setup and step-by-step browser checks with expected results, use the
[manual testing guide](guardian-manual-testing.md). It includes the separately
seeded demo user; invitation and guardian consent are left to the tester.

Use JDK 24 locally; Maven compiles with Java release 21. Start Docker Desktop, then from the repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/Start-Local.ps1
# In another terminal:
cd frontend
npm.cmd ci
npm.cmd run dev
```

Open `http://localhost:5173/#/guardian`. The existing dev-only seeded account remains available; its credentials are configured by the local setup script. Register a second synthetic account and verify through Mailpit at `http://localhost:8025` to exercise two-party consent. No real recipients or emergency calls are needed.

1. Invite the second account from Care Circle, then accept from its incoming invitations in a separate browser profile.
2. Start SOS and cancel before ten seconds. Start again and reload: activation is performed by the backend, including after server restart.
3. From the guardian account, open Alerts and accept. Only one responder can win. Resolve as the recipient or assigned responder.
4. Use incoming Care Circle membership to open remote SOS after confirmation. Only the recipient's location is used.
5. Enable a daily check-in with an explicit time, timezone and grace period. Complete today's occurrence, or allow its deadline to pass to test automatic SOS.
6. Nearby volunteers opt in on Alerts and explicitly share location. Synthetic coordinates should be used for testing. Guardians are contacted first, then nearby volunteers, then fallback.

## API contracts

All paths below are relative to `/api/v1/guardian`. Existing authenticated JWT cookies and CSRF protection apply. POST/PATCH/DELETE require `X-CSRF-TOKEN` obtained from `/api/v1/auth/csrf`. Never trust a client-supplied actor ID. Lists use zero-based `page`, 50 rows per page.

| Method/path | Body or result |
| --- | --- |
| POST `/sos/requests` | `{ "idempotencyKey": "<UUID>", "pickupAddress": "Optional synthetic address" }` |
| GET `/sos/requests`, `/sos/requests/{id}` | Latest own request / one own request, including server time and deadline |
| POST `/sos/requests/{id}/cancel` | Owner, strictly before activation deadline |
| GET `/incidents`, `/incidents/{id}`, `/incidents/{id}/timeline` | Authorized incident projections and stable ordered timeline |
| POST `/incidents/{id}/resolve` | `{ "reason": "Help arrived" }`; recipient or currently authorized assigned responder |
| POST `/location`, `/incidents/{id}/location` | `{ "latitude": 23.81, "longitude": 90.41, "accuracy": 10, "observedAt": "<current ISO instant>" }`; own location only |
| DELETE `/location` | Remove own latest point |
| POST `/care-circle/memberships/{id}/remote-sos` | `{ "idempotencyKey": "<UUID>", "confirmed": true }`; active guardian only |
| GET/PATCH `/check-ins/settings` | `{ "enabled": true, "localTime": "09:00", "timezone": "Asia/Dhaka", "graceMinutes": 15 }` |
| GET `/check-ins/today`, `/check-ins/history` | Persisted occurrence state and deadline |
| POST `/check-ins/{id}/complete` | Own pending occurrence before its deadline |
| GET `/alerts`; POST `/alerts/{id}/accept`, `/alerts/{id}/decline` | Own alerts; acceptance rechecks current eligibility and atomically claims |
| GET/PATCH `/preferences` | `{ "nearbyOptIn": false, "emailAlerts": false }` |
| GET `/notifications`; POST `/notifications/{id}/read` | Own persisted inbox/read status |
| GET `/incidents/{id}/ambulance-handoff` | Authorized pickup contract, unavailable dispatch status and emergency number; no booking |

Retries must reuse the same start/remote idempotency UUID until the outcome is known. Concurrent triggers merge into the recipient's existing active incident, recording each source. A retry of an old completed key returns that old result; it never creates another emergency. Countdown cancellation after the deadline returns 409 even if the worker has not run yet.

## Scheduling, consent and privacy

- Persisted countdown and escalation deadlines are scanned every second. Check-in materialization and missed-deadline scans run every ten seconds. Each transaction uses the recipient's PostgreSQL advisory lock; partial unique indexes enforce one active incident and one countdown. Multiple workers may retry safely.
- Escalation waits 60 seconds per populated stage by default (`pashe.guardian.stage-wait-seconds`, range 1–3600). Stages are GUARDIANS, NEIGHBORS_500M, NEIGHBORS_1KM, FALLBACK. Empty neighbor stages advance on the next scan. Overdue stages catch up after restart. Assignment stops escalation. Distance uses inclusive Haversine boundaries; duplicate alerts are suppressed across stages.
- Nearby opt-in is independent of Care Circle membership. Revoked relationships exclude that person from nearby response unless a new relationship becomes active. Both locations must be at most five minutes old for nearby discovery. Location updates older than five minutes, over 30 seconds in the future, invalid coordinates and replayed timestamps are rejected. Only one latest point is stored; hourly cleanup removes points older than 24 hours.
- Before assignment, nearby recipients receive no name, exact location, pickup address or medical summary. Active guardians and the assigned, still-authorized responder can see those fields while the incident is active. Resolution removes guardian precise-location access and neighbor incident access; the owner retains their own history. Revocation and nearby opt-out are rechecked on reads and acceptance.
- Browser location sharing requires an explicit button and runs only while the Guardian interface is open. Denying permission never prevents SOS. Leaving the page stops tracking. Stopping tracking retains the last point; Remove location deletes it. No continuous background tracking is promised.
- Schedules use IANA zones and persisted UTC occurrences. Check-in opens at local midnight and closes strictly at due time plus grace (1–120 minutes). DST gaps shift forward and repeated times use the earlier offset. Changing/disabling a schedule cancels all old pending occurrences while retaining completed/missed history. If today's configured time has passed, the new schedule begins tomorrow. Catch-up is bounded to 31 dates per scan, then continues on later scans.

## Integration boundaries and delivery

`identity.IdentityDirectory` provides verified/enabled account lookups. Guardian controllers call services; repositories own SQL. The shared notification service queues inbox/outbox rows in the same transaction as incident changes. Its worker leases up to 20 jobs, retries with exponential backoff up to five attempts and records delivery outcomes. Email is optional, generic, contains no location/medical data and is at-least-once: a crash after SMTP acceptance can cause a duplicate. External delivery is never part of the SOS acknowledgement transaction.

Polling every three seconds (five for check-ins), plus focus/reconnect refresh, is the Guardian realtime transport. Existing authenticated STOMP infrastructure is retained but SOS does not depend on it. Web Push and closed-app notifications are not implemented. The PWA precaches the app shell only: API data is not cached and offline emergency mutations are not queued.

`HealthPassportPort` is an optional module boundary, currently without a provider. Its limited snapshot allows only blood group, allergies, medications and emergency notes, each bounded to 500 characters. Missing or unavailable data is displayed explicitly. The team's merged ambulance module provides profiles/directory, not dispatch; the handoff remains unavailable and fallback links to the existing verified ambulance directory and offers a `tel:999` link without making a call or booking.

## Database and verification

Four additive migrations follow the existing authentication, donor and ambulance migrations: `V20261118000100` (Care Circle), `V20261118000200` (incidents, location, preferences, alerts and outbox), `V20261118000300` (check-ins), `V20261118000400` (deterministic schedule revision ordering). Original migrations and data are retained. This workspace applied the newly merged older ambulance migration with a one-time `SPRING_FLYWAY_OUT_OF_ORDER=true`; ordinary fresh installs need no override. Do not reset a database or edit applied migration checksums.

Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/Test-Guardian.ps1`; by default it validates all migrations in a fresh retained schema without touching application tables. Use `-IsolatedSchema:$false` only for an intentional upgrade check against the configured application schema. Isolation also avoids consuming the shared localhost authentication rate-limit bucket during repeated runs. Existing `scripts/Test-Auth.ps1` remains usable. Tests cover actual PostgreSQL responder contention, consent, exact cancellation/deadline boundaries, idempotency, location privacy, remote actor attribution, check-in catch-up/DST, outbox failure and HTTP security. Browser/device permissions and production email delivery still need environment-specific acceptance testing.

The SOS branch is prepared for publication to the project repository. No production deployment is included.

### Verified on 2026-11-18

- After integrating shared layout `a75709a`: **34 backend tests and 28 frontend tests passed**, along with production PWA build and ESLint. The sidebar routing assertion verifies that Guardian opens `#/guardian` instead of an authentication subroute. Backend validation used a fresh isolated schema.
- Full isolated validation script: **34 backend tests and 20 frontend tests passed**, production PWA build and ESLint passed.
- Existing application schema upgrade: passed before isolated validation; no database reset. Fresh schemas applied every migration and passed integration tests.
- Actual PostgreSQL contention tests: one responder winner; accept/cancel consent race; activation/cancel at the exact deadline.
- Headless Edge: all five Guardian pages passed at 390px and 1280px; no horizontal overflow, explicit location-denial feedback, SOS stays enabled and PWA prompts do not cover controls. Screenshots visually reviewed.
- Latest team integration base: `origin/develop` at `9befb36`, including ambulance profiles and their frontend.
- The earlier repeated-run 429s came from the existing auth tests' shared localhost rate-limit bucket. The validation script now defaults to a new schema and the complete run passed without weakening rate limits.


Browser smoke checks: after building the frontend, run
`node scripts/Smoke-Guardian-Browser.mjs` (local Microsoft Edge, or set `EDGE_PATH`).
This serves only synthetic API fixtures and checks all five Guardian screens at
390px and 1280px, location-permission denial and absence of install/update overlays.
Screenshots are saved under ignored `logs/guardian-browser`. Install/update prompts
remain available outside Guardian routes so they cannot obscure emergency controls.
