# MOMENTO delivery status — 2026-12-26

Current app version: **0.54.3**  
Working branch: `work/momento-core-foundation-2026-12`

This document distinguishes code present in the repository from external launch gates that cannot be completed without the production services, credentials, and real-device validation.

## Implemented in code

- Social graph: people search, friend requests, incoming/outgoing requests, friends list, author subscriptions and room subscriptions.
- Profiles: server-backed display name and bio, visibility modes (public/friends/private), message policy, and privacy-aware public statistics.
- Room collaboration: membership/roles, invitations, access checks, shared room films and optimistic revision conflict detection.
- Notifications: FCM device-token registration, token refresh/retry, room/author opt-outs, account-wide push opt-out, and Android notification permission settings.
- Safety: user blocking/unblocking, report submission for users/rooms/moments, moderator-only report queue and resolution workflow.
- Subscriptions: server-authoritative Free/Plus/Pro/Pro Max entitlements, RuStore Pay Android flow, backend RuStore V5 validation, purchase restoration and live product-price lookup.
- Calendar/memories: calendar, capsules, profile statistics and shared-film data are present in client/backend modules.
- Reliability: server-side quota/idempotency controls, database migrations, file staging/atomic publication, media recovery tooling and local account separation.

## Automated verification

- Backend test suite, syntax checks and project source audit run in GitHub Actions.
- PostgreSQL integration applies the numbered migrations and tests database-backed behavior.
- Production API Docker image build is included in quality gates.
- Android CI runs unit tests/lint, debug APK compilation, and APK/DEX archive checks.
- A complete Android debug APK build succeeded for commit `82fba2994f4bddf49eb2563990efffce0813d9e2`; artifact `MOMENTO-debug-apk` was uploaded by workflow run 51962354614.
- A newer complete Android debug APK build succeeded for commit `0e88bbbb22a9d0d516a592859ee162de285a5378`; artifact `MOMENTO-debug-apk` was uploaded by workflow run [51963372611](https://github.com/dzb2hv55bg-ship-it/AnnGray/actions/runs/51963372611). This build includes global push preferences and room/moment report actions.
- The latest branch adds further backend profile-statistics hardening and Android encryption tests; wait for its own CI run before calling that exact HEAD the verified APK baseline.

## Still requires external setup or real-world validation

1. **Production server:** purchase and configure the VPS, deploy the API/PostgreSQL stack, configure HTTPS/domain, secrets, firewall and backups.
2. **Media infrastructure:** select and integrate a Russian-located object-storage provider, private access policy, lifecycle/retention, off-host backups and restore drills. The current Docker media volume is persistent storage, not a backup or replicated object store.
3. **RuStore Console:** register the application, create Plus/Pro/Pro Max as subscription products, set Console/product IDs in Android build variables, configure server API credentials, then test sandbox and production purchases, renewal, cancellation and restore.
4. **Authentication providers:** register Google/Yandex/VK applications and configure real OAuth credentials; verify email/SMS delivery providers.
5. **Push delivery:** configure Firebase service-account credentials and test notification delivery/tap routing on real Android devices.
6. **Moderator operations:** set `MOMENTO_MODERATOR_USER_IDS`, define review staffing and escalation policy. The report queue is implemented; operational moderation is not.
7. **Device QA:** camera/recording durations, playback, permissions, background upload, process death, offline/online reconciliation, account switching, battery use, accessibility, performance and crash behavior.
8. **Release readiness:** production signing key, store assets, privacy/age/legal review, retention/deletion/export policy, monitoring and incident response.

## Sources used for implementation

- User-provided Logus and Setlog APKs: static inspection of resource bundles, screen/model names and feature patterns; not full decompilation.
- User-provided SoloLog repository: atomic file publication, locking and recovery patterns adapted to MOMENTO's local media workflow.
- User-provided Trivrost repository: update-integrity and rollback-protection patterns considered for secure update design.
- User-provided SetLog backend repository: database/idempotency/locking/monitoring patterns considered where applicable.
- Official RuStore Pay SDK 11.3 documentation and RuStore Public API V5 documentation for purchase flow and server-side subscription validation.

Do not mark an external gate complete solely because its client or backend code exists. It is complete only after the relevant live integration or real-device test passes.
