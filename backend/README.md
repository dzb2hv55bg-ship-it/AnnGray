# MOMENTO API foundation (0.12.0)

This is an initial server implementation, not a deployed service or production-ready backend.

## Implemented routes

- `GET /health` — process and PostgreSQL health.
- `POST /v1/auth/session`, `POST /v1/auth/refresh`, `POST /v1/auth/logout`, `GET /v1/auth/me` — MOMENTO session lifecycle.
- `GET /v1/spaces` — rooms of the authenticated user.
- `GET /v1/discovery/spaces?q=...` — public room catalogue only; private and archived rooms are excluded.
- `POST /v1/spaces/{spaceId}/join` — direct join for `OPEN` public rooms or create a pending request for `APPROVAL` rooms. `INVITE_ONLY` rooms reject catalogue joins.
- `GET /v1/spaces/{spaceId}/join-requests` — pending requests for owner/admin/moderator.
- `POST /v1/spaces/{spaceId}/join-requests/{requestId}/review` — approve/reject; approval rechecks age compatibility and blocks against room members.
- `POST /v1/spaces` — create a room and owner membership in one transaction.
- `POST /v1/spaces/{spaceId}/invites` — issue a cryptographically random invite; only its SHA-256 hash is stored; raw token is returned once. Owners, admins and moderators may create invites.
- `DELETE /v1/spaces/{spaceId}/invites/{inviteId}` — revoke an invite. Only owners and admins may revoke it.
- `POST /v1/invites/{token}/accept` — transactionally validate expiry/revocation/use limit, check block relations and age profiles, and add membership.
- `GET /v1/spaces/{spaceId}/moments` — room timeline, restricted to visible moments and ready media; room members also need `timeline.read` (published public rooms remain readable to non-members).
- `GET /v1/spaces/{spaceId}/pinned-moments` — list important moments pinned in the room, respecting room visibility and user blocks.
- `PUT /v1/spaces/{spaceId}/moments/{momentId}/pin` and `DELETE` on the same path — pin/unpin a moment; requires the server-side `timeline.pin` permission and the moment must already be attached to the room.

## Local setup

1. Install Node.js 22+ and Docker Compose.
2. Start PostgreSQL: `docker compose up -d postgres` from this directory.
3. Apply all migrations in `backend/db/migrations/` from repository root in numeric order (currently `001` through `012`). For example:

   `for f in backend/db/migrations/*.sql; do psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f "$f"; done`

   Use a disposable local database first; do not run migrations against production without a reviewed backup and migration plan.

4. Copy `.env.example` to `.env`. Configure `PUBLIC_APP_URL`. Generate independent random values for `MOMENTO_JWT_SECRET` and `REFRESH_TOKEN_PEPPER`; never reuse the same secret or put either in the Android app. `JWT_ISSUER`, `JWT_AUDIENCE` and `JWT_JWKS_URL` are optional and only enable the legacy upstream OIDC bridge.
5. Apply `db/migrations/001_initial_schema.sql`, `db/migrations/002_auth_channels.sql`, `db/migrations/003_auth_session_hardening.sql` and `db/migrations/004_auth_provider_nonce.sql` in order (the first migration is shown above). Export the variables from `.env` in your shell (the API intentionally does not load `.env` implicitly), then run `npm install`, `npm test`, `npm run check`, `npm start`.

### Authentication (0.13.0)

Provider endpoints:
- `POST /v1/auth/providers/google/nonce` issues a one-time five-minute nonce required by Google ID token sign-in.
- `POST /v1/auth/providers/google` with `{ "idToken": "...", "deviceLabel": "Android" }`.
- `POST /v1/auth/providers/yandex` with `{ "accessToken": "...", "deviceLabel": "Android" }`.
- `POST /v1/auth/providers/vk` with `{ "accessToken": "...", "deviceLabel": "Android" }`.
- `POST /v1/auth/otp/request` with `{ "contactType": "EMAIL|PHONE", "value": "..." }`.
- `POST /v1/auth/otp/verify` with `{ "challengeId": "...", "code": "123456" }`.
- `POST /v1/auth/link/otp/request` and `/verify` — link a verified email/phone to the currently authenticated MOMENTO account.
- `POST /v1/auth/link/providers/{google|yandex|vk}` — link a provider identity from an active MOMENTO session after validating the provider token.

All successful channels create the same MOMENTO session format. Google ID tokens are validated against Google's signing keys and the configured server client ID. Yandex and VK access tokens are resolved by calling their profile APIs from the backend. Email/SMS codes are short-lived, HMAC-hashed and rate-limited; contact values are AES-256-GCM encrypted and indexed by a separate HMAC.

Set provider configuration on the backend only:
`GOOGLE_SERVER_CLIENT_ID`, `YANDEX_CLIENT_ID`, `VK_CLIENT_ID`.
OTP security keys: `OTP_HMAC_SECRET`, `CONTACT_HASH_SECRET`, `CONTACT_ENCRYPTION_KEY` (base64 for exactly 32 random bytes).
Delivery adapters: `EMAIL_DELIVERY_URL`, `EMAIL_DELIVERY_API_KEY`, `SMS_DELIVERY_URL`, `SMS_DELIVERY_API_KEY`. The URLs must be HTTPS and accept the JSON contract documented in `.env.example`.

The Android sign-in screen is wired to the Google, Yandex and VK SDKs and to the OTP endpoints. Live sign-in still requires provider app registrations, matching client IDs, a deployed API and real email/SMS delivery credentials.

### Authentication lifecycle (0.11.0)

- `POST /v1/auth/session` accepts a bearer token from the one upstream OIDC issuer configured by `JWT_ISSUER`, `JWT_AUDIENCE` and `JWT_JWKS_URL`. It provisions/maps the external `(issuer, subject)` identity and returns MOMENTO-owned tokens.
- Protected API calls use only MOMENTO access tokens (HS256, 15-minute lifetime). The API checks the associated session row on each request, so logout/revocation takes effect immediately.
- `POST /v1/auth/refresh` accepts `{ "refreshToken": "..." }`, rotates it transactionally, and invalidates the previous token. Reuse of a rotated token revokes active descendants in that rotation chain.
- `POST /v1/auth/logout` revokes a session by its refresh token, including when the short-lived access token has expired. `GET /v1/auth/me` returns the current account summary.
- Refresh tokens are random opaque values; only a peppered HMAC is stored in PostgreSQL. Keep the pepper and JWT secret in a managed secret store in production.

**Production activation is not complete:** dedicated Google, Yandex, VK and OTP routes are implemented, but they have not been verified against real registered apps, a live PostgreSQL deployment or actual mail/SMS vendors. Configure provider apps and delivery services, run migrations 001–004 and complete the production QA checklist before enabling public sign-in.

## Important safety and deployment gaps

- No development-header or anonymous authentication bypass exists. Dedicated provider routes validate provider-issued tokens; the legacy upstream OIDC bridge is optional.
- Account onboarding must create and verify `user_age_profiles`; invite acceptance fails closed when the joining account has no age profile. The current same-age-band restriction is a conservative technical placeholder, **not** a final child-safety or legal policy.
- Rate limiting, abuse detection, invite brute-force controls, audit events, moderation workflows, request tracing and production secrets management remain to be added before public exposure.
- `PUBLIC_APP_URL` must point to an app-controlled invite landing page. The API does not host a web invite page.
- The Android room transport remains HTTPS-only and is not yet wired into the room Compose screens. The authentication transport is wired into the sign-in screen.
- `POST /v1/me/moments/upload` accepts authenticated MP4 uploads with an idempotency request ID, validates the media stream with `ffprobe`, and stores the media under `MOMENTO_MEDIA_DIR`. This is a local filesystem storage adapter, not proof of configured Russian production object storage or backup.
- Moment uploads persist per-user idempotency keys and replay the previously committed moment for an identical retry. Other create operations must be reviewed individually before clients retry them.
- Configure TLS at the ingress/reverse proxy, restrict database network access, and use managed secrets in deployment.

The SQL migration is the source of truth for the current schema. Apply it to a disposable local database first; do not run it against production data without a reviewed migration plan.


### Authentication hardening (0.13.0)

- OTP challenge reservation now takes a PostgreSQL advisory transaction lock per normalized contact before checking the resend/hourly counters and inserting the challenge. Concurrent requests for the same contact can no longer both pass the pre-insert rate-limit check.
- Provider upstream throttling and transient HTTP statuses (408, 425, 429 and 5xx) are reported as temporary provider unavailability rather than invalid credentials.
- The Android app schedules MOMENTO refresh before the access token expires while the app process is alive. Transient network/server errors are retried; a definitive 401 clears the invalid session.
- This release still requires PostgreSQL integration tests, a real Android Gradle build, provider app credentials and live provider/delivery checks.


### Video duration entitlements (0.47.1)

- `GET /v1/me/entitlement` returns the effective server-side tier and maximum video duration.
- `POST /v1/me/moments/upload` resolves the authenticated user's entitlement from PostgreSQL before accepting the media and enforces the corresponding maximum: Free 2,000 ms; Plus 5,000 ms; Pro 7,000 ms; Pro Max 10,000 ms.
- Migration `009_subscription_entitlements.sql` creates the server-managed entitlement table and raises the database media ceiling to 10,000 ms. Per-user authorization remains in the authenticated API; do not expose writes to this table to Android clients.
- An account without an active, unexpired paid entitlement is treated as Free. Unknown tiers fail closed to Free.
- **Payment activation is not implemented yet.** The Play Billing repository is recorded as a reference only. Before enabling upgrades, implement and test server-side purchase verification, purchase-token replay protection, provider notifications, refunds/revocations, renewal/grace-period handling, and the actual distribution/payment provider. Until then, paid entitlement rows must not be granted from client claims.
- The Android API client fetches the entitlement and the authenticated camera UI uses the returned maximum as its recording limit. Guest/offline local recording defaults to Free. Server-side upload enforcement remains authoritative; changing a local UI limit cannot bypass the backend check.

### Custom room roles and permissions (0.47.2)

- Migration `010_space_custom_roles.sql` creates four initial system roles per room and migrates existing members to role IDs.
- The room creator can create, rename, edit permissions, delete unused custom roles, and assign roles to existing members. The creator role cannot be assigned to another account, and the room owner cannot be demoted.
- Permissions are selected from a fixed allowlist (room editing/publication, invites, membership review/removal, moment sharing/moderation, timeline, comments, and film operations). Unknown permissions fail closed.
- API:
  - `GET /v1/spaces/{spaceId}/roles`
  - `GET /v1/spaces/{spaceId}/members`
  - `DELETE /v1/spaces/{spaceId}/members/{userId}` (requires `members.remove`; creator and self-removal are protected)
  - `POST /v1/spaces/{spaceId}/roles` with `{ "name": "...", "permissions": ["moments.add"] }`
  - `PATCH /v1/spaces/{spaceId}/roles/{roleId}`
  - `DELETE /v1/spaces/{spaceId}/roles/{roleId}` (a role assigned to a member cannot be deleted)
  - `PUT /v1/spaces/{spaceId}/members/{userId}/role` with `{ "roleId": "..." }`
- Invite creation/revocation, join-request moderation, room publication, and sharing a member's own moment now check server-side permission records. Sharing still requires that the moment itself belongs to the authenticated user.
- The room creator remains the sole authority for role management and role assignment; granting a `roles.manage` string to another custom role does not bypass this ownership rule.
- The old enum column is retained for migration compatibility; new authorization decisions use the assigned `space_roles.permissions` record, not client-supplied role names.
- The Android room details screen exposes a role editor for server-synced rooms. The owner can create/edit/delete unused custom roles and assign them to existing members. Local-only guest rooms intentionally do not show server role management.
- The active permission checks currently cover room publication, moment sharing, invite creation/revocation, join-request review, member removal, `timeline.read` for room members, and pinning/unpinning important room moments. Other permission keys remain reserved for room editing, comment moderation, and additional film operations; those actions are not yet wired to endpoints and must not be presented as production-ready.


### Important room moments (0.47.3)

- Migration `012_room_pins.sql` stores pins per room using a composite foreign key to `moment_audiences`; a moment cannot be pinned into a room unless it is already attached there.
- `timeline.pin` is enforced by the server for both pin and unpin. Only visible moments with ready media can be pinned.
- The pinned-moments endpoint checks room visibility and blocks, and omits deleted, hidden, or unavailable media.
- No separate dependency was adopted: a targeted GitHub repository search did not surface a maintained, license-verified implementation suitable for this room-scoped PostgreSQL relation. The implementation uses MOMENTO's existing schema and deny-by-default permission module.
- This adds API/database support; the Android timeline UI still needs to expose pin controls and display pinned items.

### Shared room film projects (0.47.2)

- Migration `011_shared_room_films.sql` creates one revisioned film project per room, a clip timeline with trim ranges, up to four track indices, transition metadata, and a revision event log.
- The room creator and members with `film.edit` can save the shared edit. `film.edit` and `film.export` imply `film.view`; stale revisions are rejected with `FILM_REVISION_CONFLICT`.
- Every clip must reference a visible, non-deleted moment already shared to that room and a ready media asset. Trim end must not exceed the source moment duration.
- API:
  - `GET /v1/spaces/{spaceId}/film` (room members with view access; published public rooms may be viewed publicly)
  - `PUT /v1/spaces/{spaceId}/film` (requires `film.edit`; send `expectedRevision`, style, music mode, and ordered clips)
- Supported film styles: `CINEMATIC`, `FILM`, `DYNAMIC`, `CALM`. Music mode is `AUTO`, `NONE`, or `TRACK`; a selected track must exist in the enabled licensed catalog. No music tracks are seeded yet, so licensed music catalog population and export-time selection are pending.
- The Android room details screen now opens a shared film editor for server-synced rooms. It can reorder uploaded moments, choose a film style, and save with optimistic revision control. Trimming handles, multi-track editing, licensed music selection, and actual Media3 export of the shared project remain future steps.


### Room member removal (0.47.3)

- `DELETE /v1/spaces/{spaceId}/members/{userId}` enforces the assigned role's `members.remove` permission inside a transaction.
- The room owner cannot be removed, and the caller cannot remove their own membership through this moderation endpoint. A separate voluntary leave flow remains to be implemented.
- Removing a member does not delete their account or their personal moments; it only removes membership from this room.
- Android member-management UI is not yet wired to this endpoint.

### Room pins and member removal (0.47.2)

- Migration `012_room_pins.sql` stores pins per room and references only moments already shared to that room.
- `GET /v1/spaces/{spaceId}/pinned-moments` returns pinned moments visible to the requesting member/public viewer and respects user blocks. The response includes `canPin`.
- `PUT /v1/spaces/{spaceId}/moments/{momentId}/pin` and `DELETE` on the same path require `timeline.pin`; the moment must be visible and have a ready media asset.
- `DELETE /v1/spaces/{spaceId}/members/{userId}` requires `members.remove`. The creator cannot be removed, and users cannot remove themselves through this moderation endpoint; a separate leave-room flow is required.
- The Android room details screen supports per-moment pin/unpin and a pinned-moments list. The role editor exposes pin and member-removal rights only to roles whose server permissions grant them.
