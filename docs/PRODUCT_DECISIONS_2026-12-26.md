# MOMENTO — product decisions and core implementation baseline
Date: 2026-12-26
Base: main @ a6e8b54765e2acef97a7b349530705593a61c1e1

This document records owner-approved product decisions. It is not a claim that the features are already implemented.

## Product and platform
- Android is the first platform; iOS follows later. Tablet/foldable-specific work is out of initial scope.
- Build a fully working core before expanding the release scope.
- Preserve the existing MOMENTO visual identity and warm light/dark palettes. Competitor apps are UX references only.
- One user account has one profile. A local no-registration mode is required.
- Registration providers: email, Google, Apple, phone, Yandex and VK.
- User data and media storage are intended to be hosted in Russia. Deployment and vendor selection remain to be verified.
- User-selected profile visibility and configurable direct-message permissions.
- Minimum product age: 13+. The user chose date-of-birth entry only, full app feature access, no parental dashboard, and no separate child mode. This is a product requirement, not a legal compliance determination.

## Rooms and media
- Rooms support flexible membership size (no fixed product cap).
- Room creator defines custom role names and assigns permissions to each role.
- Required room features: co-authored/shared rooms, collaborative room movie, shared timeline, recording reminders, invite links, co-authors and pinned moments.
- Initial free recording duration: 2 seconds.
- Subscription recording limits: Plus 5 seconds, Pro 7 seconds, Pro Max 10 seconds.
- Export individual moments and generated movies to device gallery.
- Preserve offline recording, local archive and retryable synchronization when connectivity returns.
- Keep moments as short videos; do not introduce photo posts or long-form uploads into the core format.

## Engagement and discovery
- Preserve and complete engagement ratings, author levels, daily recording quests, achievements, rewards, gems (diamond currency), personalized/public rankings and recommendations.
- Level/rating inputs include publication volume, consistency, audience activity, subscribers, originality/quality signals and collaborative participation. Avoid rewarding spam or artificial engagement.
- Daily quest focus selected by owner: recording a video moment. Weekly/monthly quest structures may be designed as supporting progression, not as a replacement.
- Recommendations use popularity, watched rooms and interests; user can disable personalization.
- Paid promotion of public rooms is allowed as a future monetization capability.
- No seasons or timed competitive events in the initial scope.

## Memories
- Day movie is manually started by the user; user can choose music and a montage style.
- Provide cinematic, film, dynamic and calm montage styles.
- Time capsules may be sent to self, friends and room participants.
- Annual recap movies are required.
- Full personal archive export is required.

## Communication and moderation
- Private, group and room chats.
- Text, reactions and attachments; no voice messages requirement in this baseline.
- All notification categories are required, with user controls.
- Moderation model: automated detection, user reports and human review.

## Monetization (approved direction; exact pricing/benefits not yet approved)
- Free core + ads.
- Cheapest paid tier removes ads; higher tiers also have no ads.
- Additional cloud storage is subscription-gated; no one-off storage purchase.
- Premium movie styles, room/profile customization, room backgrounds, chat emoji and app themes are candidate subscription benefits.
- Profile cosmetics requested for consideration: animated nickname, animated avatar, special/custom emoji, profile background and avatar frame.
- Tier-by-tier cosmetic/storage/creation benefits and prices must be designed and approved before implementation. Do not silently invent prices or final entitlements.

## Data and account lifecycle
- Retention depends on account/subscription tier; exact limits and downgrade behavior require a separate decision.
- User permits privacy-respecting, transparently disclosed product analytics.
- Account deletion should be immediate after explicit confirmation, including server-side data, media, sessions, tokens and local data, subject to legally required retention exceptions that must be identified before release.
- No separate profile switching/multiple profiles.

## Implementation order
1. Establish verified baseline and reconcile stale documentation/version references.
2. Make onboarding, age/date-of-birth handling, guest/local mode and account lifecycle coherent.
3. Complete camera capture and entitlement enforcement (2/5/7/10 seconds) with tests.
4. Connect room UI to authenticated backend; implement custom role/permission model and server-side authorization.
5. Complete private media upload/storage and durable offline synchronization.
6. Implement chat, notifications, moderation and reporting.
7. Complete memories, export and movie generation.
8. Complete engagement/gems/recommendations and subscription/ad entitlements.
9. Verify CI, integration tests and a physical-device test plan before release.

## Known baseline gaps to address
- Current Android age gate is 14+, asks only for birth year, and stores only a local confirmation timestamp. It must be reconciled with the approved 13+ full-date-of-birth product requirement and backend onboarding.
- Current room UI explicitly displays local-only rooms; backend README says room transport is not wired into Compose screens.
- Backend README says media upload/storage is not implemented; client upload queue must not be treated as end-to-end working until server storage and authorization exist.
- Backend README lists Google, Yandex, VK, email and phone; Apple provider support is not documented as implemented.
- Current camera code has a hard-coded 2–5 second range and uses runBlocking in the recording finalize callback for filter export. Subscription-aware limits and non-blocking finalization are required.
- AccountDeletion currently deletes local databases/files only; it is not proof of server-side account deletion.
- Current root README and backend README are stale/inconsistent with later implementation history and need reconciliation.
- The current backend README identifies missing production rate limiting/abuse controls, audit events, request tracing and production secret management.
- Do not claim production readiness, legal compliance, end-to-end encryption, working payments, or complete media sync without evidence and tests.
