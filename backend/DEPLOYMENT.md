# MOMENTO API deployment preparation

This stack is prepared for a fresh Linux VPS with Docker Engine and the Docker Compose plugin. It does not provision a server, DNS, a Russian data centre, a backup service, payment processing, provider credentials or a production object-storage account.

## Deployment prerequisites

- Choose a VPS and storage provider whose data-centre location and backup locations are contractually confirmed to be in the Russian Federation. This repository cannot verify a provider's location or compliance.
- Register a domain and point its DNS A/AAAA records to the VPS.
- Allow inbound TCP 80/443 (and UDP 443 for HTTP/3). Do not expose PostgreSQL or the API port publicly.
- Install a supported Docker Engine and Compose plugin.
- Provide enough persistent disk for PostgreSQL and video uploads. The current media adapter stores MP4 files on a mounted local Docker volume; it is not yet a Russian object-storage integration, replicated storage, or a backup strategy.

## First deployment

1. Copy `.env.production.example` to `.env.production` on the server and fill every required value. Generate independent secrets; use a 64-character hexadecimal PostgreSQL password to avoid URL-encoding ambiguity.
2. Keep `.env.production` out of Git and restrict its permissions: `chmod 600 .env.production`.
3. Check DNS and firewall rules before starting Caddy. Caddy obtains and renews HTTPS certificates automatically when the hostname resolves publicly and ports 80/443 are reachable.
4. Build images and start PostgreSQL:
   `docker compose --env-file .env.production -f compose.production.yaml up -d --build postgres`
5. Apply numbered migrations once through the checksum-tracked migration runner:
   `docker compose --env-file .env.production -f compose.production.yaml --profile tools run --rm migrate`
   The runner takes a PostgreSQL advisory lock, applies each migration in its own transaction, records its SHA-256 checksum, skips an unchanged applied migration, and refuses to continue if an already-applied migration file has changed.
6. Start the API and HTTPS ingress:
   `docker compose --env-file .env.production -f compose.production.yaml up -d --build api caddy`
7. Check:
   `curl --fail https://$MOMENTO_DOMAIN/health`
   `curl --fail https://$MOMENTO_DOMAIN/ready`
   `docker compose --env-file .env.production -f compose.production.yaml ps`
8. Inspect logs without printing secrets:
   `docker compose --env-file .env.production -f compose.production.yaml logs --tail=200 api caddy`

## Connect the Android build to this server

After HTTPS is live, set the GitHub Actions repository variable `MOMENTO_API_URL` to the exact public API origin (for example, `https://api.your-domain.ru`, without a trailing path). The Android APK workflow uses this variable to compile a live-auth build. If it is absent, CI deliberately produces an offline preview APK that cannot connect to the server.

Provider IDs and any signing material belong in the appropriate protected repository variables/secrets, never in the app source or ordinary Git files. Re-run the Android APK workflow after setting the API URL; verify the artifact and then test sign-in, room creation, invite links and uploads against the live server.

## Dependency reproducibility

The backend has a committed `package-lock.json`. CI installs the exact dependency graph with `npm ci`, and the production Dockerfile also uses `npm ci --omit=dev`. Keep `package.json` and `package-lock.json` in sync; dependency changes must update both files and pass the lockfile workflow. The dependency graph is reproducible at the npm-lockfile level, although the base Node image and operating-system packages should be pinned/digested before a long-lived production release.

## Updates and migrations

- Back up PostgreSQL and media storage before every deployment that changes the schema or upload behavior.
- Review migration diffs before running them on a database with real user data. Never edit a migration after it has been applied; create a new forward-only migration instead. The checksum runner intentionally blocks changed applied migrations.
- Build and test a new image before replacing the running API. Keep the previous image tag available for rollback.
- Back up PostgreSQL and `momento_media` together and periodically test restoration. The current Compose file defines persistent volumes but does not configure automated off-host backups.
- PostgreSQL is on a private Docker network and has no published host port. Use a secured SSH tunnel for administration.

## Required push and moderation configuration

- `FCM_PROJECT_ID`, `FCM_CLIENT_EMAIL`, and `FCM_PRIVATE_KEY` for server-side FCM OAuth; use the Firebase service-account private key only as a server secret.
- `MOMENTO_MODERATOR_USER_IDS` as a comma-separated allowlist of verified MOMENTO user UUIDs allowed to review safety reports and custom emoji submissions.
- Account-wide push opt-out is stored on the MOMENTO user record; room/author notification switches remain independent per subscription.

## Current deployment boundaries

The API container includes FFmpeg/ffprobe because upload validation probes MP4 files. It runs as the unprivileged Node user. Caddy is the only public service and proxies HTTPS traffic to the API.

The current media adapter writes files to `MOMENTO_MEDIA_DIR`. Before public launch, replace or augment this with a Russian-located object-storage adapter, private bucket policies, signed download URLs, lifecycle/retention rules, malware/content scanning as appropriate, quota enforcement, backup/restore drills and storage monitoring.

Production sign-in still requires actual Google/Yandex/VK app registration and working email/SMS delivery credentials. RuStore V5 subscription validation, FCM token delivery, account-wide push preferences, user blocking, safety reports and a moderator review queue are implemented in code; live activation still requires real credentials, moderator IDs, sandbox/production tests, staffed moderation operations, rate limiting, observability, incident response, privacy/legal review and the final age policy. The Compose stack alone does not make these production-ready.

Do not publish the service to real users until those launch gates and the Android/server integration tests have passed.


## Verified CI baseline (2026-12-26)

- Commit `37874913fc7dba412a84ffbb97437e484d40e41b` passed the MOMENTO quality gates, backend tests, PostgreSQL integration/migration tests, secret scanning and production Docker image build.
- The same commit passed Android unit tests/lint, the HTTPS API configuration gate, debug APK compilation, and APK archive/DEX validation. Artifact `MOMENTO-debug-apk` was uploaded by workflow run [51964975968](https://github.com/dzb2hv55bg-ship-it/AnnGray/actions/runs/51964975968). SHA-256: `539591f48c1824be5004c39018a5c50ad2b75fb070eb7c6834808934d74be898`.
- The artifact includes the RuStore purchase/restore flow and acknowledgement state, server-backed profile/privacy, global and per-subscription push preferences, safety reporting/blocking, and room/moment report actions.
- The build validates the HTTPS API base URL configuration; it does **not** prove that the API is reachable, that OTP/OAuth works end-to-end, or that a real RuStore purchase succeeds.
- This commit is the current fully green CI baseline. Use a newer green Actions run if any later changes are added; this APK is still a debug artifact, not a production-signed release.
- CI success does not validate production object storage, off-host backups, real provider delivery, moderator operations, legal compliance or real-device behavior.


## Conservative media-file recovery

The API stages new uploads inside `MOMENTO_MEDIA_DIR` before atomically renaming them to their final UUID filename. A failed request removes its own staged/final file where possible. Process termination can still leave old staging files or a final MP4 that was published immediately before a database transaction failed.

The maintenance command only considers:
- root-level `.momento-upload-<UUID>.tmp` staging files older than 24 hours;
- root-level `<UUID>.mp4` files older than 24 hours that have no matching key in either `media_assets` or `custom_emojis`.

It ignores unknown filenames, directories, symlinks, recent files, and every database-referenced key. The default is **dry-run** and does not delete anything:

`docker compose --env-file .env.production -f compose.production.yaml --profile tools run --rm api npm run recover-media`

Review the output before explicitly applying cleanup:

`docker compose --env-file .env.production -f compose.production.yaml --profile tools run --rm api npm run recover-media -- --apply`

Run only during maintenance, after confirming no deployment or restore is in progress. This is a conservative filesystem cleanup, not a substitute for backups or a full media integrity audit. It does not repair missing database rows or delete old user media referenced by the database.
