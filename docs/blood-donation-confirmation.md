# F4 — Donation confirmation and records (FR-14)

## Workflow

1. A donor accepts a matching alert (FR-13). Acceptance is not collection.
2. The donor opens Donation alerts and selects **Show donation code**. The server issues a cryptographically random UUID, or returns the existing one for that accepted alert. Share only after the hospital collects the unit.
3. The requester opens My requests and enters the code for that particular request. Only the request owner may confirm.
4. The backend locks the request row, then the donor profile row. A successful transaction records one confirmed donation, increments the request's confirmed-unit count, marks it FULFILLED if the target is reached, and updates the donor's last confirmed donation date. A retry of the same code does not count again, even if the request has subsequently closed.
5. The donor opens Donation history to see confirmed records, the configured next eligible date, and download a certificate.

## API contracts (authenticated, existing session/CSRF rules)

| Method | Path (under `/api/v1/blood`) | Result |
|---|---|---|
| POST | `/donor-alerts/{requestId}/donation-code` | `{ "code": "uuid" }`, only accepted donor, active request |
| POST | `/requests/{requestId}/confirm-donation` | `{ "code": "uuid" }` request body; updated BloodRequest response |
| GET | `/donations` | `donations`, `lastDonationDate`, `nextEligibleDate`, `cooldownDays`, `hasProfile` |
| GET | `/donations/{donationId}/certificate` | attachment, `application/pdf`, confirmed donor only |

The donor alert projection includes `donationConfirmed`. Confirmation codes are not included in history or certificates. Requests for another user's records or invalid codes return 404; expired/full requests or disallowed states return 409. Only the existing authenticated session principal determines ownership. No user ID is accepted from the request body.

## Persistence and policy

`V20261218103300__create_blood_donation_records.sql` adds a single donation record per accepted alert, a unique code, and an enforced floor for the last confirmed donation date. Existing accepted alerts can obtain their code on demand. The migration does not modify previous Flyway files. Each code represents one unit (same prototype assumption as matching). Confirmation must occur before the request deadline; late/new confirmations are refused. The donation date is the confirmation date in the configured matching date zone, not an independently verified clinical date. A donor may not confirm another donation within the configured cooldown of their latest confirmed record. Donors can still self-report other donation dates, but cannot edit away the confirmed date. This is a prototype workflow, not a clinical clearance mechanism; actual screening and collection must be done by the hospital. Existing FR-13 limitations (e.g., no acceptance withdrawal or automatic replacement of a donor who fails to attend) are not changed.

The PDF is a requester-confirmed Pashe acknowledgement, not a hospital-issued certificate. It uses Java's built-in headless image/JPEG support and system logical fonts, so no shared dependency changes are required. The PDF is rasterized (not searchable/selectable); appropriate OS fonts are needed for Bengali names. Do not store actual certificates or confirmation codes in Git.

## Local verification

From `backend/`: `./mvnw test` (Windows: `./mvnw.cmd test`). From `frontend/`: `npm run build`, `npm run lint`, `npm run test`.

Optional real PostgreSQL concurrency test: set `PASHE_F4_TEST_JDBC_URL`, `PASHE_F4_TEST_DB_USER`, and `PASHE_F4_TEST_DB_PASSWORD` to a **local development/test** PostgreSQL database. It creates and removes a randomly named isolated schema and applies Flyway migrations there. The database role must be allowed to create schemas. Run `./mvnw.cmd -Dtest=DonationConfirmationPostgresTest test`. Never use production credentials. Without the test URL, the PostgreSQL test is skipped.

Manual smoke test with synthetic accounts: create donor and requester, create an active one-unit request at nearby coordinates, wait for matching, accept, reveal code, verify another requester cannot confirm, confirm as owner, verify 1/1 and FULFILLED, retry via API to verify 1/1 remains, verify donor history/next date/certificate, then edit the donor profile to a blank/earlier date and verify the confirmed date remains. Test expired requests and reconnect behavior. Existing F1–F3 tests must still pass.
