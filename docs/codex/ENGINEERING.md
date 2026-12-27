# Инженерный статус и очередь работ

## Контрольная точка
Состояние до документационного переноса: HEAD `d5cd8409cb4e5d521510d286a42375e4cc5e9546`, PR #2 open/draft/not merged, base main. GitHub Actions для этого SHA, pull_request: 
- [Android APK build 51965607315](https://github.com/dzb2hv55bg-ship-it/AnnGray/actions/runs/51965607315): success.
- [MOMENTO quality gates 51965607301](https://github.com/dzb2hv55bg-ship-it/AnnGray/actions/runs/51965607301): success.
- [Backend dependency reproducibility 51965607302](https://github.com/dzb2hv55bg-ship-it/AnnGray/actions/runs/51965607302): success.
- Artifact MOMENTO-debug-apk, ID 17918628155, архив 32,427,960 bytes, digest sha256:7187d540f58667b1eaf4999bae719e8d18e8fb2cad2e4e87984d71d199911f4b, API metadata, не хеш отдельного APK. Build/debug, не production-signed. Офлайн/лайв конфигурацию проверять по логам конкретного запуска, не выводить секреты. CI новой документационной ревизии проверять отдельно.
- Предыдущий проверенный код: 37874913fc7dba412a84ffbb97437e484d40e41b, [артефакт 51964975968](https://github.com/dzb2hv55bg-ship-it/AnnGray/actions/runs/51964975968). Старые отчеты о невозможности сборки относятся к старым ревизиям.
- Состав CI: unit + lint Android, APK/DEX, Node tests/syntax/source audit, migration/PG integration, compose validation/image build, secret scan, lockfile. Не свидетельство физического устройства, live API или оплаты.

## Карта реализации
- Android: Kotlin Compose, Material3, CameraX, Media3 1.8.0, SQLite, WorkManager, encrypted session vault, FCM, RuStore Pay. `app/src/main/java/ru/momento/app/`: MainActivity, UI (CameraScreen, MomentoApp, ProfileExperience, RoomRolesDialog, RoomFilmDialog, LifeCalendarScreen, RuStoreSubscriptionScreen, SafetyModerationScreen), data (LocalMomentDatabase, LocalSpaceDatabase, MomentUploadWorker, MomentoMessagingService), network (MomentoApiClient). 
- Backend: Node 22+ ESM, PostgreSQL 17, jose/pg, API in backend/src/server.js; modules auth/OTP/provider, spaces/space-permissions/room-pins/room-films, media-upload, friend-graph/profile, calendar/capsules, moment-comments/reactions, custom-emojis/moderation, room-chat, push-notifications, rustore-payments, entitlements, safety. Numbered migrations through 020. Server sessions/refresh, access-checked timelines, idempotency/quota, atomic file staging and maintenance recovery. Backend package version 0.47.0 distinct from Android 0.54.3.
- Deploy: Docker Compose + Caddy + PG private network, FFmpeg/ffprobe, persistent local volume; backend/DEPLOYMENT.md. Persistent volume is not object storage/backup. API base via public HTTPS property; preview explicit opt-in.
- [DELIVERY_STATUS](../DELIVERY_STATUS_2026-12-26.md), [backend README](../../backend/README.md), [ROOM_SYNC_STAGE](../ROOM_SYNC_STAGE_0.54.3.md) and current source describe limits; some historic README/QA statements predate implemented features.

## Status / definition of done
| Area | Evidence level | Remaining acceptance |
|---|---|---|
| Build & dependencies | Green exact pre-handoff SHA | Recheck every new SHA; emulator/physical devices, release signing |
| Social/profile | Client/backend code, tests; PR change list | A/B accounts, friend requests, subscription updates, privacy/block checks, offline states |
| Rooms collaboration | Roles/invites/pins/films and revision checks in source/test | Two-device create/join/leave/remove; all permission denials, shared publish/order/conflict, media playback/download |
| Capture & sync | CameraX/SQLite/worker, stable IDs/idempotent API | Tier limits by file metadata, low disk, crash/restart, interrupted uploads, no duplicate/cross-account leak, timeline reconcile both ways |
| Calendar/memories | Modules present | Week/month/all, capsule lifecycle, video avatar, day/week/year movie and authorized MP4 export on device |
| Billing | Catalog, custom emojis, RuStore validation/restore code | Real Console products, sandbox and live activation/renew/cancel/expiry/restore, entitlement account binding; all premium flag-to-feature enforcement |
| Notifications/moderation | FCM/token/settings and report queue present | Real delivery/tap/action, global/per-channel opt-out, staff operations, abuse throttling and report handling |
| Engagement/chat | Existing requirements and partial modules | Audit full end-to-end paths, quests/levels/rankings/recommendations/gems, private/group/room chat, notification categories |
| Infrastructure/production | Compose template/CI | VPS/DNS/HTTPS, Russia object storage/backup/restore, OAuth/OTP/FCM, monitoring, legal review, production signing and closed beta |

## Recommended next work (prioritized; no speculative completion)
P0: inspect latest head, verify actual UI/API remote timeline/media sync; add A→B integration coverage for private/public rooms, role authorization and offline queues; close gaps in playback, download and reconciliation, creation/delete, invitations and shared-film conflicts. Use disposable PG and no real data.
P0: verify camera duration 2/5/7/10, reject overlimit at API independent of client/timer; ensure atomic file recovery and process death; test account switching, guest mode, empty/permission/error/loading states. Audit remaining hard-coded 5s legacy UI/rules.
P0: verify identity, age 13+ full DOB, secure token rotation and full deletion/export; actual Google/Yandex/VK/email/SMS, Apple scope. Production moderation and minor protection before inviting public.
P1: audit/fill premium features including room packs and moderation, scheduled publication, expanded films/export/quality, analytics, family aggregator, themes/profile cosmetics, animations, extended offline and archive. Preserve free lawful export. Exercise downgrade and expiry. Compare server catalog to UI and write paths.
P1: finish calendar/capsules/film rendering, chat, gamification/discovery/notification preferences; no removing requested functionality. Validate dark/light and accessibility.
External P0 in parallel when owner provides inputs: VPS region/resources, domain/TLS, private backup storage and restore drill, secrets/provider configs; real RuStore and FCM; closed group device QA with exact artifact. Do not spend or deploy without permission.
Release only after public-data privacy/retention legal review, abuse moderation, monitoring, incident response, release signing identity, distribution update compatibility, assets and tested rollback. Use reference [REMAINING_STAGES](../REMAINING_STAGES.md) and acceptance, not percentage guesses.

For weekly report: exact commit/PR, CI jobs/artifacts, tests run + skips, completed paths, remaining priorities, risks and external owner inputs. Update evidence instead of repeatedly rewriting plan.

## Проверка прав на видео комнаты

На исходном `b41248c` шкала комнаты проверяла `timeline.read`, а обработчик видео опирался на членство и видимость комнаты. Теперь открытие и скачивание видео проверяют роль участника. Право `timeline.pin` также разрешает чтение. Владелец сохраняет доступ к собственному видео, а открытые опубликованные комнаты доступны гостям и посетителям.

Локальный прогон с PostgreSQL 17 проверяет публикацию A→B, доступ автора и владельца, чтение посетителем, отзыв членства и отказ участнику с ограниченной ролью. Проверка охватывает SQL, используемый маршрутом видео. Физические устройства, поведение уже скачанного файла после отзыва, очередь Android и доставка на реальном API требуют отдельной проверки.

При ответе HTTP 403 на запрос общей шкалы Android закрывает активное воспроизведение скачанного момента, очищает строки кеша шкалы в SQLite и скачанные MP4/частичные загрузки этой комнаты для текущего аккаунта. Локальные оригиналы и файлы других комнат остаются на диске. При временном сетевом сбое и HTTP 401 кеш остаётся доступен. Клиент узнаёт об отзыве доступа при открытии или обновлении шкалы с доступным API. Полностью офлайн уже скачанный материал может воспроизводиться до получения отказа.

Для приёмки на двух Android-устройствах: A публикует момент, B скачивает его и проверяет воспроизведение без сети, A отзывает доступ, B подключается и обновляет комнату. Проверить исчезновение момента, сохранность локального оригинала B и невозможность повторного воспроизведения после перезапуска клиента. Модульные тесты проверяют файловую изоляцию очистки и проверку идентификаторов.

## Длительность записи

Остановка записи по 100-мс таймеру интерфейса могла дать MP4 за пределами тарифа. Теперь лимит выставляет CameraX по времени записываемого медиа. Запас 50 мс оставляет место для финального кадра и аудио; событие достижения лимита обрабатывается как завершение с обязательной проверкой файла. Для номинального двухсекундного момента Android и API принимают контейнер от 1,900 с и записывают длительность от 2000 мс. Сервер по-прежнему проверяет верхнюю границу тарифа по фактической длительности ffprobe до округления. Проверка приёмки: снять клипы со звуком и без него на физических Android, измерить длительность MP4 и проверить публикацию на каждом тарифе. Запись по умолчанию начинается без отсчёта; таймер можно включить на экране камеры.

Подтверждение записи ждёт вставки в SQLite и в гостевом режиме, и в режиме аккаунта. Камера проверяет длительность результата фильтра перед атомарной заменой файла с тем же именем. Ошибка фильтра или недопустимая длительность обработанной копии оставляет исходную запись пригодной для сохранения. Успешная замена использует то же имя, поэтому восстановление после сбоя не создаёт вторую запись из исходника. Если локальная привязка к комнате не удалась, момент остаётся в личном архиве и с этого экрана не отправляется автоматически. На телефоне проверить возврат в архив после записи, запись с фильтром и восстановление после завершения процесса до индексации.

При синхронизации WorkManager продолжает обработку очереди после ошибки отдельного ролика. Отсутствующий файл или постоянная ошибка оставляют соответствующий элемент со статусом ошибки; остальные загруженные видео комнаты можно привязать. Публичная публикация комнаты ждёт полной привязки её моментов. Отмена фоновой задачи передаётся WorkManager, а при следующем запуске незавершённая загрузка восстанавливается с прежним ключом идемпотентности.

При первом запуске показываем только согласие на обработку данных. В профиле можно указать, изменить или убрать дату рождения. Она сохраняется только на устройстве для текущего профиля. Проверка календарной даты и 13-летнего возраста применяется только при её вводе. Серверные проверки приглашений, прав и блокировок не изменены.

Гость использует основные вкладки, профиль и настройки. Каталог и поиск показывают карточки без входа в комнату. Форма создания работает как предпросмотр без сохранения. У гостя отдельные идентификатор устройства, архив и локальные капсулы. Записи прошлых версий остались в локальном аккаунте, поскольку раньше он был общим для обоих режимов.
