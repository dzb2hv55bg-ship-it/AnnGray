# MOMENTO subscription architecture

Status: approved candidate matrix and foundational server entitlement contract.
This document separates implemented entitlement metadata from feature delivery work. A flag in the catalog is not proof that the corresponding client/server feature is complete.

## Tier matrix

| Capability | Free | Plus | Pro | Pro Max |
|---|---|---|---|---|
| Maximum moment duration | 2 s | 5 s | 7 s | 10 s |
| Custom emojis owned | 0 | 5 | 10 | 25 |
| Profile themes | Base | Plus | Pro | Max |
| Filters | Base | Plus | All | All |
| Day film | Basic | Styles | Advanced | Max |
| Cloud storage | 5 GB | 25 GB | 100 GB | 500 GB |
| Expanded analytics | Basic | Basic | Advanced | Full |
| Scheduled publications | 0 | 0 | 50 queued | 200 queued |
| Room management | Basic | Plus | Advanced | Max |
| Family plan | Not available | Not available | Separate add-on | Included, 5 seats |
| Animated avatar | No | No | Standard | Premium |
| Export quality | Standard | High | Full HD | Maximum source quality |
| Offline cache | 256 MB | 1 GB | 5 GB | 20 GB |
| Full archive export | No | No | No | Yes |

All byte quotas are binary values in code (1 GiB = 1024^3 bytes; 1 MiB = 1024^2 bytes). Product UI must label them consistently; do not silently mix GB/MB and GiB/MiB.

## Free baseline that must remain available

- Create and view rooms within ordinary product limits.
- View public rooms and participate where room permissions allow.
- Standard reactions, comments, search, basic calendar and basic day film.
- Basic profile, privacy settings, block/report, child-safety controls and account security.
- Basic offline cache and access to content already downloaded.
- User data export and account deletion rights required by applicable law are not subscription benefits.

Paid tiers may expand capacity, creative options and creator tooling. They must not weaken privacy, security, moderation or child-safety controls.

## Entitlement source of truth

1. user_entitlements is the server-side source of the active tier.
2. The API derives all limits from backend/src/entitlements.js; never trust client-supplied tier, quota, feature flags or duration.
3. GET /v1/subscription/entitlements returns the effective entitlement for the authenticated user.
4. Every write path that consumes paid capacity must check the entitlement server-side, transactionally where a race could exceed a quota.
5. On expiry, cancellation or invalid entitlement, the effective plan falls back to Free. Existing user content is not deleted when a paid quota is reduced; new uploads are blocked or require cleanup until within quota.

## Family subscription model

Family membership is a separate billing aggregate, not a shared login:
- A family plan has an owner, a bounded seat count, status and billing period.
- Each member keeps an independent account, identity, privacy settings, rooms and personal archive.
- Pro may purchase the family add-on; Pro Max includes up to five seats.
- A member's own active higher tier should not be downgraded by joining a family plan.
- Child accounts, parental controls and age-appropriate discovery remain governed by safety policy, not by payment tier.
- Invite, accept, remove and transfer-owner operations require explicit authorization and audit events.

Suggested future tables: family_subscriptions, family_memberships, family_invites. Do not reuse room membership tables for billing membership.

## Feature delivery contracts

- Storage: track original bytes, derivatives, temporary processing files and retention. Enforce quota atomically before accepting uploads. Do not count only the compressed thumbnail.
- Themes and filters: catalog assets by stable IDs and minimum tier; store selected IDs, not client-provided executable styles.
- Day films: keep the basic automatic film free; paid tiers unlock editing presets, ordering, transitions and export profiles. Preserve room permission checks.
- Analytics: aggregate privacy-safe counts; expose detailed audience/time series only to Pro/Pro Max. Do not expose private viewers or child analytics.
- Scheduled publication: persist scheduled jobs with timezone, idempotency key, owner, target room and status. Recheck room access, moderation and entitlement at execution time.
- Room management: build on existing room roles/permissions. Subscription levels may increase configurable controls, never bypass owner consent or room-level permissions.
- Animated avatars: accept a constrained, scanned media format and bounded duration/size; use static fallback where unsupported.
- Export: use an asynchronous export job, server-side authorization and signed expiring download URLs. The output resolution cannot exceed source quality.
- Offline: client cache limits are advisory for UX, while server controls download manifests and account/device limits. Do not remove already-downloaded user data on downgrade.
- Full archive: export all user-owned data and media through a job with progress, expiry and audit trail. Include only content the user is authorized to export.

## Implementation sequence

1. Server entitlement catalog and authenticated entitlement endpoint.
2. Storage quota accounting and enforcement.
3. Custom emoji moderation, public asset delivery and room pack permissions.
4. Profile themes, filters and day-film presets.
5. Scheduled publication and room-management tier controls.
6. Analytics, export jobs and offline sync quotas.
7. Family billing aggregate and invitation lifecycle.
8. Animated avatars and complete archive export.

Each stage requires API tests, PostgreSQL migration tests where applicable, Android UI integration and downgrade/expiry tests before being marked complete.


## Custom emoji moderation

Custom emoji uploads are private and start in `PENDING` moderation state. Platform review is separate from per-room moderator roles.

- Configure `MOMENTO_MODERATOR_USER_IDS` as a comma-separated allowlist of internal MOMENTO user UUIDs on the API server.
- `GET /v1/moderation/custom-emojis?limit=50` lists pending submissions for allowlisted platform moderators.
- `POST /v1/moderation/custom-emojis/{emojiId}` accepts `{"decision":"APPROVE"|"REJECT","reason":"optional note"}`.
- Approval changes moderation state to `VISIBLE`; rejection changes it to `REMOVED`. Each decision is written to `moderation_actions`.
- If the allowlist is unset, no account has platform moderation access through these routes.

Uploads currently accept PNG only. The Android picker normalizes selected images to PNG, bounded to 128×128 pixels and 256 KiB. The API validates the PNG signature, chunk boundaries, CRC values, IHDR fields, decompressed pixel-data length and row filter bytes before storing it. WebP is intentionally rejected until the server has a full decoder; header-only RIFF inspection is not sufficient to trust image data.

This is a backend moderation foundation. It does not yet provide an operator dashboard, automated image-content screening, or room-scoped emoji pack management.
