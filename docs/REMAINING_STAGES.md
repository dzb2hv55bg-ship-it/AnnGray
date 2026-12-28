# MOMENTO: remaining delivery gates

Current implementation status and source/verification notes are maintained in [DELIVERY_STATUS_2026-12-26.md](DELIVERY_STATUS_2026-12-26.md).

The original delivery stages remain the acceptance framework:

1. **Build** — trusted Gradle wrapper, pinned toolchain, clean CI debug APK and artifact validation.
2. **Identity** — Google, Yandex, VK, email and SMS live-provider verification; token refresh, sign-out and offline owner binding.
3. **Capture/archive** — real 2–10s tier-limited MP4 recordings, playback, offline storage and crash recovery.
4. **Sync** — network loss, token expiry, process death, account switching and idempotent retry tests; no duplicates or cross-account uploads.
5. **Rooms** — role/permission matrix, invitations, public/private access, joint diary and shared-film conflict handling.
6. **Memories** — live video avatar, week/month/all-time calendar, statistics and one-year-plus time capsules.
7. **Infrastructure/safety** — Russian object storage, off-host backups, restoration, moderation operations, child-safety and Russian legal/privacy review.
8. **Release** — real-device end-to-end tests, accessibility/performance, crash monitoring, signing, store assets and rollout.

A stage is complete only when its acceptance gate passes. Repository code, passing backend tests, or an APK artifact do not by themselves prove production deployment, real provider payments, device behavior, backup recovery, or legal compliance.
