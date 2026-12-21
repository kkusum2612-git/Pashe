# Emergency QR Health Passport (FR-15)

Self-reported summary; not a verified medical record. Only the signed-in account can modify its medical information. All fields are strings, with `UNKNOWN` supported for blood group. Empty free-text fields mean not provided, not necessarily no medical issues. Use synthetic data during testing.

## Unified profile and navigation

- My Profile (`#/auth/profile`): personal account details, medical information, and optional blood donation preferences. Each section saves independently.
- Health Passport (`#/auth/health-passport`): dedicated emergency shortcut with a distinct medical-card icon; read-only medical summary, QR generation, download, link preview and revocation.
- Blood Center: requests, alerts, history, and a shortcut to My Profile for donor preferences.
- The `health_passports.blood_group` field is authoritative. The donor table keeps a synchronized compatibility column for matching. Both writers lock the same user row and update their records in a transaction. Editing medical information never creates a donor enrollment.
- Existing donor-only users receive a medical profile with their existing group. If stored medical and donor groups disagree, both become UNKNOWN, and donation availability is disabled until the owner confirms the group and explicitly enables availability again. Donation history and other profile fields are retained.

## Endpoints

- `GET /api/v1/health-passport/me`: 200 with `{passport, tokenActive, token}`; 404 before initial save. Token is null if inactive or not recoverable.
- `PUT /api/v1/health-passport/me`: `{bloodGroup, allergies, medicalConditions, currentMedicines, emergencyContacts}`; returns the owner view. The passport includes `updatedAt`. Invalid fields produce 400.
- `POST /api/v1/health-passport/me/token`: returns `{token}`; replaces the old token. Requires a saved medical profile.
- `DELETE /api/v1/health-passport/me/token`: 204; idempotent revocation.
- `GET /api/v1/health-passport/emergency`: no login needed; requires `X-Passport-Token` header. Returns the summary only, or 404 for missing, malformed, unknown, revoked or disabled/unverified account tokens.
- `PATCH /api/v1/blood/donor-profile`: existing donor payload. Requires the submitted known blood group to match the canonical group; rejects stale values (409). The previous PUT remains compatible and writes both medical and donor group in one transaction.

## Token storage and key management

A token is a random 256-bit bearer secret. The public lookup uses its SHA-256 hash. For authenticated owner recovery, the database also stores AES-256-GCM ciphertext with a fresh nonce and owner UUID bound as associated data. The encryption key is derived with HMAC-SHA256 and a dedicated context label. Configure `PASHE_HEALTH_PASSPORT_TOKEN_KEY` as a stable base64-encoded secret containing at least 32 random bytes; if omitted, the existing JWT secret is used with the same domain-separated derivation. Keep the key outside source control and the database; preserve it across application restarts and instances. Changing it makes older ciphertext unrecoverable; the old public link remains valid until revoked or replaced.

The additive migration cannot recover existing hash-only tokens. Those links remain valid and owners can explicitly regenerate once to restore QR display.

Use existing session and CSRF mechanisms for authenticated mutations. Keep the bearer token in the browser URL fragment (`#/emergency-passport/<token>`) rather than the API URL. The frontend sends it via a custom header and never caches, logs, or persists the summary or raw token in browser storage. Use the local QR renderer; never send the token to an external QR generation service. Owner responses are no-store and owner-only. Show explicit sharing consent before issuing; anyone with the QR can see the live summary until revoked. Inform users that editing active medical information updates shared content. Revocation cannot erase copies already made by viewers. Use a reachable HTTPS app origin in production.

## Verification before integration

Test authenticated read/write, invalid payloads, unauthenticated private routes, CSRF, public access with no/expired login cookie, token reload and rotation, revocation, cross-account isolation, disabling the owner, and absence of personal account identifiers or tokens in public responses. Test SQL migration against PostgreSQL, including legacy conflicting profiles. Confirm PWA does not cache either private or public passport data. Guardian SOS attachment remains a separate follow-up step.
