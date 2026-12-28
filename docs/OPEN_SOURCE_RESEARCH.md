# Open-source research register

Research date: 2026-12-26  
Target branch: `work/momento-core-foundation-2026-12`

This register records repositories inspected before implementation. A repository listed here is a reference, not an automatic dependency. MOMENTO keeps its own product behavior, UI, visual language, API contracts, and architecture. No third-party source files have been copied into the app as part of this research entry.

## Android camera and short-video capture

### Google Jetpack Camera App
- Repository: https://github.com/google/jetpack-camera-app
- Purpose: official CameraX + Kotlin + Jetpack Compose reference app; useful for recording lifecycle, camera session setup, viewfinder, video capture, and device compatibility patterns.
- Default branch: `main`
- Latest commit inspected: `705b84dfb6508ca39fb6a0583e106602c552de91` (2026-12-23)
- Repository metadata inspected: updated 2026-12-24; not archived; 33 open issues at inspection.
- License: Apache-2.0 (repository metadata and LICENSE file inspected).
- Decision: **reference only; no code imported yet**. Review the current capture path and test patterns against MOMENTO's existing CameraX implementation before making changes. Do not copy the full camera app or its UI.

### Android Camera Samples
- Repository: https://github.com/android/camera-samples
- Purpose: official Compose-first catalog of CameraX/Camera2 samples, including video recording, pause/resume, stabilization, zoom, and effects.
- Default branch: `main`
- Latest commit inspected: `154c954abc5c80dddf07d264319cf89a3e1ccda9` (2026-11-03)
- License: Apache-2.0 (repository's public license metadata to be rechecked before any source-file reuse).
- Decision: **reference only**. Prefer its official CameraX sample patterns over abandoned community wrappers. The older `TBSten/camerax-compose` repository explicitly says it is obsolete following the official CameraX Compose artifacts and is archived; do not adopt it.

## Offline-first architecture

### Android Architecture Samples
- Repository: https://github.com/android/architecture-samples
- Purpose: official Android architecture examples using Compose, Navigation, ViewModels, Flow, repository/data-source separation, Room, and fake remote data sources.
- Default branch: `main`
- Latest commit inspected: `ee66e1526b84c026615df032c705842b7d2a521f` (2025-07-17)
- Repository metadata inspected: updated 2026-12-25; not archived.
- License: Apache-2.0.
- Decision: **architecture reference only**. Its sample app is not a drop-in sync engine and does not replace MOMENTO's existing backend or Room schema.

### Now in Android (official Android sample)
- Repository: https://github.com/android/nowinandroid
- Default branch: `main`
- Exact commit inspected: `2982e63cb691ad49cd009aab43dc206fee6699c2` (2026-10-20)
- Repository metadata inspected 2026-12-26: not archived; Apache-2.0; LICENSE file confirms Apache License 2.0.
- Files inspected: `OfflineFirstNewsRepository.kt`, `OfflineFirstNewsRepositoryTest.kt`, and the architecture learning journey.
- Relevant patterns: UI reads from a local database-backed Flow; repository syncs remote changes in bounded batches; updates local storage in FK-safe order; unit tests use deterministic fake DAOs/network sources.
- Decision: **reference only; no source imported**. Apply the local-source-of-truth and repository-mediated sync principles when completing MOMENTO's room timeline/media cache. MOMENTO's own schema, APIs, screens and visual style remain authoritative.

### Android Developers offline-first guidance
- Documentation: https://developer.android.com/topic/architecture/data-layer/offline-first
- Decision: use as authoritative design guidance for a local source of truth, repository-mediated data access, queued writes, and background synchronization. No code copied.


## Subscription purchase reference

### Google Play Billing Samples
- Repository: https://github.com/googlesamples/play-billing-samples
- Purpose: official Google sample for Play Billing product queries, purchase flow, and subscription handling.
- Default branch: `main`
- Latest commit inspected: `9a0ff8e53373bf43865391864688f6b94b992928` (2026-11-30)
- Repository metadata inspected: pushed 2026-11-30; not archived; 3 open issues at inspection.
- License: Apache-2.0 (LICENSE file inspected).
- Decision: **reference only; no dependency or billing code imported**. MOMENTO still needs to choose and validate its real Android distribution and payment channels. A Play Billing purchase must be verified by a trusted server before a paid entitlement is granted; a client callback alone is not proof of payment.


## Room permissions and custom roles

### AccessControl (Node.js RBAC/ABAC reference)
- Repository: https://github.com/onury/accesscontrol
- Default branch: `master`
- Exact commit inspected: `470b8b49a033d8ecc5a489bd0dcbfc4fe04a272a` (2026-12-18)
- Package version inspected: `3.1.7`; package license: MIT; Node engine: `>=20`.
- Repository metadata inspected: not archived; 2,331 stars and 1 open issue at inspection.
- Reviewed: README, package.json, LICENSE, current commit metadata. Package dependencies are `dtrexp@1.3.0` and `notation@3.0.6`.
- Relevant ideas: deny-by-default permission checks, explicit operation names, ownership-aware checks, permission allowlists, and auditability.
- Decision: **reference only; no package or source code imported**. MOMENTO's room-specific role definitions are persisted in PostgreSQL and require owner-only role assignment, so a separate in-memory grant engine would create a second authorization source. The implementation uses a narrow server-side permission vocabulary and database-backed role assignments, inspired by these safety principles.
- Compatibility note: the package's Node >=20 requirement is compatible with MOMENTO's declared Node >=22, but this alone is not a reason to add the dependency.


## Room member moderation

- Research query: GitHub repositories for Node.js/PostgreSQL room member moderation and role-based removal.
- Result: no maintained, license-verified repository with a directly reusable fit was selected.
- Decision: no dependency or third-party source imported. Member removal reuses MOMENTO's existing PostgreSQL-backed `members.remove` permission and protects the room owner; a separate leave-room flow is still required for voluntary departure.

## Room-scoped pinned moments

- Research query: GitHub repositories for Node.js/PostgreSQL room or chat moderation and message pinning.
- Result: the search did not identify a sufficiently maintained, license-verified project with a directly reusable room-scoped pin model.
- Existing authorization reference: AccessControl (MIT), recorded above; its deny-by-default and explicit-permission concepts are applied through MOMENTO's existing database-backed timeline.pin permission.
- Decision: no dependency or third-party source imported. MOMENTO uses a relational room_pins table with a composite foreign key to moment_audiences, ensuring a moment can only be pinned to a room where it is already shared. Visibility and user-block checks remain in the API.

## Shared film assembly and video editing

### AndroidX Media3 Transformer demo (official)
- Repository: https://github.com/androidx/media
- Default branch: `release`
- Exact commit inspected: `c2ad13e8f34b72c4b4bf63bfa0af811e0f129e14` (2026-12-15)
- Repository metadata inspected: pushed 2026-12-24; not archived; Apache-2.0.
- Files inspected: `demos/transformer/README.md`, `demos/transformer/build.gradle.kts`, `TransformerActivity.java`, and `LICENSE`.
- Current upstream Media3 version at that commit: 1.11.2.
- Decision: **official API and demo reference**. Prefer Media3 Transformer for trimming, effects, composition and MP4 export. No demo app UI or source files imported. MOMENTO currently declares Media3 1.8.0, so any upgrade must align ExoPlayer/UI/Transformer/effect artifacts to one compatible version and pass device/export tests before release.

### OpenCut Android editor
- Repository: https://github.com/zaitxcode/opencut
- Default branch: `main`
- Exact commit inspected: `89af7e7edeeebe432769064957f3d1a9deadcbb4` (2026-10-22)
- Repository metadata inspected: not archived; MIT; 9 stars; 0 open issues at inspection.
- Files inspected: `README.md`, `LICENSE`, `app/build.gradle.kts`.
- Relevant ideas: a non-destructive timeline model with source/target time ranges, split/trim/move operations, undo/redo, and a single preview/export renderer.
- Decision: **reference only; no code imported**. The project is small and uses a different rendering architecture; MOMENTO should keep its own warm visual style and use the official Media3 pipeline for export.

### VideomatorNG (not adopted)
- Repository: https://github.com/michael-dev/videomator
- Default branch: `master`; exact commit inspected: `943ee24edb2759e3c3a3050bc4570c8d7d543c76` (2026-12-08).
- Repository metadata inspected: pushed 2026-12-08; not archived; 0 open issues; GitHub license metadata and LICENSE file confirm AGPL-3.0.
- Decision: **not adopted**. Its multitrack editing features are relevant for comparison, but AGPL obligations require a separate legal review and the app is not a suitable source to copy into MOMENTO's current distribution model.

### Official Media3 Transformer documentation
- Editing guide: https://developer.android.com/media/implement/editing-app
- Transformer guide: https://developer.android.com/media/media3/transformer
- Decision: use as primary API documentation for the shared-film export engine; no source code copied.


### Matrix room pinned-events specification (reference only)
- Repository: https://github.com/matrix-org/matrix-spec
- Default branch: `main`; exact commit inspected: `a54c00c461d4d116d1e09355b7d37e7fef2d03c2` (2026-12-19).
- Repository metadata inspected: not archived; Apache-2.0; 1,096 open issues at inspection.
- Reviewed the `m.room.pinned_events` event schema and example.
- Relevant design principle: pins are scoped to a room and reference existing room events rather than globally changing the underlying event.
- Decision: **protocol reference only; no Matrix code or dependency imported**. MOMENTO uses its own room/moment IDs, permissions, and PostgreSQL model.

## Adoption rules
1. Before importing code or adding a dependency, inspect the exact file, upstream commit, license and notices, dependency tree, maintenance state, known vulnerabilities, and compatibility with MOMENTO's Kotlin/Compose/AGP versions.
2. Keep any imported code minimal and attributable. Record exact file paths, commit SHA, license, modifications, and NOTICE/attribution requirements here.
3. Do not copy proprietary competitor implementations. GPL/AGPL sources require a separate legal review and are not adopted by default.
4. A passing build is necessary but does not prove camera behavior, synchronization correctness, security, or production readiness; add focused unit/integration/device tests.


## Room recording reminders and scheduling

- Research query: GitHub repositories for maintained Android/Kotlin WorkManager or room-specific recording reminder implementations.
- Candidate inspected: https://github.com/android/architecture-components-samples — archived; not suitable as a maintained implementation source.
- Candidate inspected: https://github.com/zawadz88/android-workmanager-sync-sample — community sync sample; not selected as a reminder implementation because MOMENTO already has a user-visible local alarm scheduler and the sample addresses background data sync rather than exact-time user reminders. No source was imported.
- Search result: no maintained, license-verified repository with a directly reusable fit for MOMENTO's room-targeted recording reminder UX was selected.
- Decision: keep the existing Android platform AlarmManager-based scheduler. It already persists one account-scoped reminder stream, supports exact-alarm permission fallback, avoids duplicate deliveries, and can launch directly into a selected room. The feature change only exposes the existing room target selector in the room UI; no dependency was added.


## Offline-first room reconciliation

- Research query: Android/Kotlin repositories for offline-first Room/local database synchronization and retry-safe server reconciliation.
- Candidates returned: CristianPrincipi/Steady-Habit-Tracker, ksuh811998/OfflineNotes, ojasmishra2406/Loopwell, CristianPrincipi/StillNote. None was imported: no verified license/architecture fit was established for MOMENTO's SQLite schema and authenticated Node API.
- Decision: reuse MOMENTO's existing stable local room UUID as the server `clientRoomId` idempotency key. On authenticated startup, retry local rooms without a remote mapping, then import server memberships into the local room index. This avoids adding a sync dependency or generating duplicate rooms after a network interruption.
- Validation required: PostgreSQL integration tests and Android compile/behavior checks on the latest branch head. The current implementation imports room metadata only; remote moment timeline/media reconciliation remains a separate unfinished integration.


## Chat architecture research

- Research query: Node.js real-time chat examples using WebSockets, Redis pub/sub and persistent room messaging.
- Candidate inspected: https://github.com/redis-developer/basic-redis-chat-app-demo-nodejs (default branch `main`); README, `package.json`, and MIT license inspected.
- The example demonstrates Socket.IO + Redis pub/sub, but its package manifest uses Redis 3 / Socket.IO 3 and a Redis-specific data model; it does not match MOMENTO's PostgreSQL-owned membership, room permissions, account/session model or Android Compose client.
- Decision: **not imported**. Do not introduce Redis solely to copy this demo. First build persistent, permission-checked message APIs on MOMENTO's existing PostgreSQL model; choose a realtime transport only after server deployment constraints and scale requirements are known. Polling can be the initial transport, with WebSocket delivery added behind the same authorization layer.
- No third-party code or dependency was added.


## Shared-room upload and offline timeline cache

- Research query: maintained Android/Kotlin WorkManager upload queue and Media3/SQLite offline timeline cache repositories. No suitable license-verified repository was found in the targeted search.
- Decision: keep the existing MOMENTO WorkManager upload pipeline, stable request IDs, authenticated media download client and Media3 playback. Explicitly attached moments now queue for private as well as public rooms; public discovery remains gated by explicit publication. The room screen's existing cursor-based remote timeline is retained, with metadata persisted in the account-scoped SQLite room index and video bytes cached in app-private storage on demand.
- No third-party code or dependency was imported for this work.

## Проверка приложенных файлов и обновление камеры

- `setlog.apk`: имя архива относится к Setlog, но манифест принадлежит Aptoide 10.0.6. Проверено Android SDK `aapt dump badging` и ZIP CRC. Архив Logus 2.1.5 не передался в рабочую среду из-за лимита 32 МиБ на файл. Метаданные Logus в реестре отражают прежнюю проверку, запуск приложения в этом проходе не выполнялся.
- Проверены актуальные срезы [Trivrost](https://github.com/setlog/trivrost/tree/acee274f050992531762baf17d9fc7ca485b5bd4) (MIT, настольный загрузчик), [Sherpa](https://github.com/setlog-app/sherpa-seitai/tree/0de30ac13e7ee2f447d44ccd8100b797504e2c79) (веб-карта участника LINE MINI App), [debug-k8s](https://github.com/setlog/debug-k8s/tree/c3b377e8903bafc9afcc2506ce1518502471ee8c) (пример отладки сервиса Go), [SetLog](https://github.com/VisedFeline121/SetLog/tree/af4cb3a85f81eb5f34f4c1bf691711027a55478b) (backend тренировок с идемпотентностью и оптимистическими блокировками). Для текущей доработки камера использует существующие зависимости MOMENTO. Сторонний код и ресурсы не добавлены.
- В `CameraScreen.kt` камера запрашивается при открытии, микрофон — отдельным действием. После возврата из настроек разрешения считываются повторно. Во время отсчёта кнопка заблокирована, коэффициент pinch-жеста применяется напрямую. Приёмка на устройстве: отказ камеры, возврат из настроек, запись без звука и со звуком, повторные касания во время отсчёта, неподвижный и плавный pinch.

## Свайпы карточек «Твои комнаты»

- [Open UI · Honk 1899138391](https://raw.githubusercontent.com/21ar/open-ui/main/guides/references/1899138391/DESIGN.md): уменьшение и затухание соседних карточек при смене фокуса.
- [Open UI · Wabi 1747140354](https://raw.githubusercontent.com/21ar/open-ui/main/guides/references/1747140354/DESIGN.md): привязка к центру с мягкой пружиной после отпускания.
- Использованы существующие карточки, палитра и Compose Foundation Pager. Карусель сохраняет фиксированную рамку, отдельное открытие комнаты, управление кнопками и стрелками и учитывает системный масштаб анимаций. Из референсов перенесены принципы движения.

## Превью архива и реакции

- [Scroll Video Website, e61e534](https://github.com/musoyangrigor/scroll-video-website-skill/tree/e61e534f9e828215f25b0b153bb705988dbb90c1) (MIT): подготовить лишь нужные кадры. Android-архив использует видимые миниатюры, до двух параллельных извлечений и 8 МиБ кеша в памяти в пределах экрана. Один Media3-плеер открывается по нажатию. Для реализации использованы Android API и существующие зависимости MOMENTO.
- [Fluxer, 6aa78b4](https://github.com/fluxerapp/fluxer/blob/6aa78b49b8c9992f0acbcc959beaa6abb1f64f65/fluxer_api/src/api/channel/tests/ReactionRemovalPermissions.test.ts) (AGPL-3.0): раздельно проверить право удаления своей и чужой реакции. PostgreSQL-сценарий MOMENTO проверяет, что после замены своего кастомного эмодзи обычным пользователь может снять свою реакцию, а реакция другого участника сохраняется. Исходники Fluxer не добавлены.

## Навигация в плеере архива

- [Screenbox, c6f3923](https://github.com/huynhsontung/Screenbox/tree/c6f39235206dbf7f02c559452f35cb9c397e9f9e) (GPL-3.0) — ориентир по навигации по списку внутри плеера. MOMENTO использует собственную реализацию на Media3: один экземпляр плеера на открытый просмотр, смена медиа по кнопкам, сохранение пропорций и пауза при уходе в фон. Код Windows/LibVLC не импортирован.
- [frame-rust, 87e3ce7](https://github.com/aliumutidiz/frame-rust/tree/87e3ce7d1809a5392fb01025273dae85d7f7a71d) (GPL-3.0) — Windows-движок живых обоев. Ориентир для остановки анимации вне активного экрана; движок не подходит Android.
- [OP Studio, f07ed1e](https://github.com/ZSeven-W/op-studio/tree/f07ed1e87bd14e174994eb10a92ed33923ebece3) (MIT) — векторные макеты и экспорт GLB. Подходит для подготовки собственных иллюстраций при отдельной задаче дизайна.
- [Cinetic, 07e41b2](https://github.com/Leonxlnx/cinetic/tree/07e41b240ad41e3831732b2257e491882b6c4ef3) (MIT) и [Herk Edit Kit, 10511e5](https://github.com/nateherkai/herk-edit-kit/tree/10511e5af86fc47756ea89803b397422e2d89284) — референсы сценариев монтажа и промоматериалов. Шаблоны и ассеты не импортированы; для Herk Edit Kit метаданные GitHub не указали стандартную лицензию.
- [ICM Architect, 8bc2f56](https://github.com/RinDig/icm-architect/tree/8bc2f5610d3843b3ffa31a142effe6b6337fef3c) (MIT) — организация рабочих папок агента. К интерфейсу приложения неприменим.

## Иерархия главного экрана комнат

- [Material Design 3 UI Skill, 82783f7](https://github.com/skydashnet/material-design-3-ui-skill/tree/82783f76de4a5b08a60421cae935cf8de7ca1ee8) (MIT): рекомендации по компактному одноколоночному экрану, касаниям от 48 dp и строкам без фиксированной высоты. В MOMENTO запись выделена отдельной панелью, а вторичные кнопки переносятся при нехватке ширины.
- [Gallery, 20603fb](https://github.com/googol-apps/Gallery/tree/20603fb7a06e4a5cc9f237c40f0ae689b704e5af) (Apache-2.0) и [Now in Android, 2982e63](https://github.com/android/nowinandroid/tree/2982e63cb691ad49cd009aab43dc206fee6699c2) (Apache-2.0): ориентиры для Compose-списков, состояний экрана и визуальной проверки на нескольких размерах. Свои комнаты показаны раньше фильтра, а результаты фильтра используют ленивые карточки.
- [UI UX Pro Max, 6232af2](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill/tree/6232af2d96dd32274d7fbbac67c3ae3f3fffc71d), [UI/UX Design Pro](https://github.com/saifyxpro/ui-ux-design-pro-skill) и [Taste Skill](https://github.com/Leonxlnx/taste-skill) — вспомогательные ориентиры по визуальной иерархии. Внешние скрипты, шрифты и ассеты не устанавливались. Использованы локальные токены Compose.
