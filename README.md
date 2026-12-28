# MOMENTO

MOMENTO is an Android-first short-video diary built around rooms: personal rooms, shared rooms and public rooms. The Android client uses Kotlin and Jetpack Compose; the backend uses Node.js and PostgreSQL.

**Repository status:** active implementation and deployment preparation. This is not a public release. CI and end-to-end checks must be green before installing on a phone; live provider, storage and server checks require the production-like server environment.

## Continue development in Codex

Start with [AGENTS.md](AGENTS.md) and [Codex handoff](docs/codex/START_HERE.md). The working branch and current verification baseline are documented there.

## Product rules currently encoded

- Video moments only; no photo posts or long-form uploads.
- Maximum duration is server-authoritative: Free 2 seconds, Plus 5 seconds, Pro 7 seconds, Pro Max 10 seconds.
- Rooms support custom roles and server-enforced permissions, invite lifecycle, room timelines, pinned moments and revisioned shared-film projects.
- The approved visual direction and warm MOMENTO palette remain the product design baseline.

## Repository layout

- `app/` — Android application (Kotlin, Jetpack Compose, CameraX, Media3).
- `backend/` — Node.js API, PostgreSQL migrations, upload validation and deployment assets.
- `docs/` — product decisions, implementation history, open-source research and engineering notes.
- `.github/workflows/` — Android APK build and backend/database quality gates.

## Development and verification

Backend:
```bash
cd backend
npm install --no-audit --no-fund
npm test
npm run check
```

Android:
- Use JDK 17 and Android SDK platform 37.
- Restore the official Gradle Wrapper JAR with `bash scripts/restore_gradle_wrapper.sh`.
- A live-auth APK build requires a public HTTPS API URL:
  `./gradlew clean assembleDebug -PmomentoApiBaseUrl=https://YOUR_API_HOST -PmomentoRequireLiveAuth=true`
- The offline preview build is intentionally non-production and must not be used to test real sign-in or server features.

Run GitHub Actions for the exact branch head and inspect the artifacts/logs before treating a build as successful.

## Server deployment preparation

The backend now includes:
- A production Node container with FFmpeg/ffprobe and an unprivileged runtime user.
- A PostgreSQL migration runner with advisory locking and SHA-256 migration checksums.
- A production Compose stack with private PostgreSQL/API networking and Caddy HTTPS ingress.
- A production environment template and deployment guide.

Start with [backend/DEPLOYMENT.md](backend/DEPLOYMENT.md). The Compose stack is a deployment template; it does not prove Russian data residency or create backups/object storage. The selected VPS, database volumes, video storage and backups must all be verified to be in Russia before real user data is processed.

## Important launch gates still open

- Green CI for the latest commit, real Android APK build and device QA.
- Complete server-backed Compose integration for rooms, invites, membership, timelines, playback, uploads and offline sync.
- Real Google/Yandex/VK credentials and working email/SMS delivery services.
- Russian object storage, lifecycle/retention, quotas, off-host backups and restore testing.
- Payment provider and server-side purchase verification; client claims must never grant paid entitlements.
- Production rate limiting, anti-abuse, moderation, observability and incident response.
- Complete account deletion/export workflows and legal/privacy/age-policy review.

Do not expose MOMENTO to public users until these gates have been closed and the end-to-end system has been tested on the chosen Russian server.

## Engineering references

- [Backend API and deployment notes](backend/README.md)
- [Product decisions](docs/PRODUCT_DECISIONS_2026-12-26.md)
- [Open-source research and attribution register](docs/OPEN_SOURCE_RESEARCH.md)
- [Implementation log](docs/IMPLEMENTATION_LOG.md)
