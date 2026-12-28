# MOMENTO backend

Node.js 22+ API, PostgreSQL 17 schema, and local MP4 validation/storage adapter.

This is a deployable service foundation, **not yet a public production launch**. Production activation still depends on a Russian-located hosting/storage decision, real provider credentials and mail/SMS delivery, tested backup/restore, security and legal review, and live Android/API verification.

## Main API capabilities in source

- MOMENTO-owned access/refresh sessions, refresh rotation and logout/revocation.
- Google, Yandex and VK provider token validation adapters; email/phone OTP delivery adapters.
- Authenticated room creation/listing, public discovery, join policies and approval requests.
- Cryptographically random invite creation, acceptance and revocation.
- Room timelines, custom roles/permissions, member removal, pinned moments and revisioned shared-film projects.
- Server-authoritative video duration entitlements: Free 2 s, Plus 5 s, Pro 7 s, Pro Max 10 s.
- Upload validation via FFmpeg/ffprobe and an on-disk media adapter.

The Android client now reconciles local/server room metadata and can issue/share server-backed invitations; invite links open an Android deep link and accept membership. Remote moment timeline/media reconciliation is still incomplete. See the repository implementation log and PR checks for the exact current state.

Authentication schema history includes `002_auth_channels.sql`, `003_auth_session_hardening.sql` and `004_auth_provider_nonce.sql`; apply all numbered migrations in order with the migration runner.\n\n## Local development

Requirements: Node.js 22+, Docker Engine/Compose, and (for upload validation) FFmpeg/ffprobe.

1. Start PostgreSQL: `docker compose up -d postgres`.
2. Copy `.env.example` to `.env`; configure independent secrets and provider/delivery settings as needed. The API does not auto-load `.env`; export variables in the shell or use a local env loader.
3. Apply the numbered migrations to a fresh development database:
   `DATABASE_URL="$DATABASE_URL" npm run migrate`
4. Run checks:
   `npm install --no-audit --no-fund`
   `npm test`
   `npm run check`
5. Set `MOMENTO_MEDIA_DIR` to a writable persistent directory, then run `npm start`.

The schema history includes `003_auth_session_hardening.sql` (refresh-token/session hardening) and the later numbered migrations through `020_push_notification_preferences.sql`. Review the SQL files in `db/migrations/` in order before applying them to any database with existing data.

The migration runner applies each numbered SQL file in a transaction, records its SHA-256 checksum, uses a PostgreSQL advisory lock, skips unchanged applied migrations, and stops if an applied migration's checksum has changed. It is safe to re-run on the same database. It is intended for a fresh database or a database whose schema history has been explicitly reconciled; do not point it at an existing production database without a reviewed migration plan.

## Production deployment preparation

See [DEPLOYMENT.md](DEPLOYMENT.md), [compose.production.yaml](compose.production.yaml), [Dockerfile](Dockerfile), and [.env.production.example](.env.production.example).

The Compose stack contains PostgreSQL, the API, a one-shot migration runner and Caddy HTTPS ingress. PostgreSQL and API ports are not published to the public host; Caddy is the public ingress. The API container includes FFmpeg and runs as the unprivileged Node user.

The current media adapter stores videos on a Docker volume. That volume is persistent across container recreation but is **not** replicated object storage or a backup. Before launch, configure an approved Russian storage provider, private access, backup and tested restoration. Verify all storage and backup regions contractually.

## Required production configuration

- `DATABASE_URL`
- `PUBLIC_APP_URL` (public HTTPS host; the API serves a basic `/invite/{token}` landing page that opens the Android `momento://invite/{token}` deep link)
- `MOMENTO_JWT_SECRET`, `MOMENTO_JWT_ISSUER`, `MOMENTO_JWT_AUDIENCE`
- `REFRESH_TOKEN_PEPPER`
- For RuStore Pay subscriptions: `RUSTORE_API_KEY_ID`, `RUSTORE_API_PRIVATE_KEY`, `RUSTORE_PACKAGE_NAME`, `RUSTORE_PRODUCT_PLUS_ID`, `RUSTORE_PRODUCT_PRO_ID`, `RUSTORE_PRODUCT_PRO_MAX_ID`, and `RUSTORE_USE_SANDBOX`.
- `MOMENTO_MEDIA_DIR`
- For Firebase Cloud Messaging: `FCM_PROJECT_ID`, `FCM_CLIENT_EMAIL`, and `FCM_PRIVATE_KEY` (service-account credentials); optionally `FCM_ACCESS_TOKEN` as a short-lived fallback.
- For moderator access to the report queue: `MOMENTO_MODERATOR_USER_IDS` (comma-separated MOMENTO user UUIDs).
- For email/phone OTP: `OTP_HMAC_SECRET`, `CONTACT_HASH_SECRET`, `CONTACT_ENCRYPTION_KEY`, and working HTTPS email/SMS delivery adapters.
- For social sign-in: real Google/Yandex/VK app registrations and server-side credentials.

Never put server secrets in the Android app or source control. The Android build requires a public HTTPS API base URL for a live-auth build.

## Not launch-ready yet

- Complete Android server-backed room flow, remote moment timeline/media reconciliation, sync/retry/offline conflict handling and media playback/download integration.
- Russian object storage, lifecycle/retention, quota policy, off-host backups and restore drills.
- Live provider/OTP delivery verification and complete account deletion/data export workflows.
- RuStore Pay SDK and server-side V5 subscription validation are implemented. Live activation still requires the RuStore Console application/products, API key and a sandbox/production purchase test. Paid entitlements are never granted from client claims.
- Production rate limiting, anti-abuse automation, staffed moderation operations and response SLAs, monitoring/alerting, audit/incident procedures.
- Final legal/privacy/age-policy review and app-store readiness.

Do not expose the API to public users until these gates and the end-to-end Android/server checks are complete.
