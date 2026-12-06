# FR-13 — donor matching engine (first increment)

The `blood.matching` package contains a pure rule engine and an internal Spring service.
The service obtains preliminary candidates through `DonorProfileRepository`; no public donor-search endpoint is exposed. The requester and donor coordinates never leave this service in its match results (only internal donor UUID and approximate distance). Candidates with no location are skipped, including legacy profiles. Requester-only blood requests without hospital coordinates remain valid but cannot be searched.

Optional environment variables (no secrets):

| Variable | Prototype default |
| --- | --- |
| `PASHE_BLOOD_MATCHING_COOLDOWN_DAYS` | `120` |
| `PASHE_BLOOD_MATCHING_ALLOW_COMPATIBLE_GROUPS` | `true` (false = exact blood group only) |
| `PASHE_BLOOD_MATCHING_RADII_KM` | `5,10,20,50` |
| `PASHE_BLOOD_MATCHING_DATE_ZONE` | `Asia/Dhaka` |

The cooldown uses calendar days in the configured zone, inclusive of the cutoff day. Missing last donation date means no donation reported. Red-cell ABO/Rh compatibility is directional and is not applicable to every blood product. This is preliminary outreach only, not medical clearance; confirm the actual policy with the supervising clinician or blood bank before deployment. The engine assumes one potential unit per accepted donor and does not treat acceptance as donation confirmation. Haversine distance is straight-line distance, not driving distance or travel time. The repository currently scans available located candidates meeting the date cutoff; consider geographic indexing if the candidate pool grows.

The next increment must persist search stages/deadlines, recheck eligibility, deduplicate alerts, deliver notifications, handle acceptance/decline and expiry with transactions and record-level authorization, and continue search when more donors are needed. This increment does not yet initiate or schedule searches, send alerts, change counts or modify the UI. Only confirmed units can fulfill a blood request (FR-12/FR-14).

## Durable search and alert records

`V20261206034500__add_blood_matching_search_and_alerts.sql` adds the next search stage and deadline to blood requests and a `blood_donor_alerts` table. The stage is the next radius to scan (zero-based). The scheduler scans due active requests with coordinates and unmet demand, then locks and rechecks each request in its own transaction. Inserting an alert is idempotent via the composite primary key. Alert creation and advancement commit together. The final radius repeats until demand is met or the request expires; persisted deadlines survive restarts. Previously created active requests with coordinates are included; expired or fulfilled requests and legacy requests missing coordinates are skipped.

Configuration defaults: `PASHE_BLOOD_MATCHING_INTERVAL_SECONDS=300` and `PASHE_BLOOD_MATCHING_POLL_MS=10000`. Use a shorter interval only for local testing. No separate scheduler dependency is needed. Alerts are durable internal records, not yet delivered to the donor UI; this increment does not expose any donor identity, hospital address or matching endpoint. Acceptance, decline, stale-eligibility revalidation and integration with shared notification channels remain to be implemented. The search never changes accepted or confirmed counts. The maximum-radius repeat and five-minute interval are proposed prototype defaults, not clinical or SRS-mandated rules.

### In-app inbox and responses

- Authenticated `GET /api/v1/blood/donor-alerts` returns only the current user's alerts. The inbox is displayed above the donor profile and refreshes every 15 seconds while online.
- Authenticated, CSRF-protected `POST /api/v1/blood/donor-alerts/{requestId}/accept` and `/decline` record a final response. Same-response retries are idempotent; opposing responses return 409. No alert ownership returns 404.
- Acceptance locks the request, rechecks availability, group, cooldown and location against the configured maximum radius, and locks the donor profile. The count increment is guarded by capacity and deadline and committed with the alert response. Decline never increments counts. Existing requester polling reflects accepted counts; confirmation and fulfillment still depend on FR-14.
- Detailed hospital directions are returned only to accepted donors. Distance is approximate straight-line distance at alert creation, not a route or current position.
- Prototype assumes one potential unit per accepted donor. Withdrawal and cross-request booking constraints are not implemented. Hospital screening is required. This increment is an in-app inbox, not the shared Web Push/email notification service (FR-S02).

### Hospital location preview and navigation

The donor-scoped alert response includes nullable `hospitalLatitude` and `hospitalLongitude` for active, unexpired pending or accepted alerts (not declined alerts). The donor UI lazily mounts the existing Leaflet component in read-only mode; it never writes coordinates. Accepted donors can open Google Maps directions using only the hospital coordinates, with no origin or room details in the URL. Closed alerts hide travel controls. Missing or invalid coordinates display a fallback. The inbox uses the same date formatting as the request page. No new database migration or dependency is needed.
