# Границы приложения

Ветка PR #2 собирает ru.momento.app на Kotlin, Compose и SQLite. Android min 24, target 36, compile 37. Сервер Node + PostgreSQL. Отдельная ветка codex/momento-expo использует другой пакет и схему Supabase. Данные не переносились. В PR нет цели iOS и проекта Expo, поэтому проверки этих платформ BLOCKED.

## Путь записи

1. Согласие → выбор режима → MomentoApp. Дата рождения задаётся в профиле. Гость может изучать вкладки и настройки. Открытие комнаты и её сохранение требуют выхода из гостевого режима.
2. CameraX пишет pending в каталоге аккаунта. Проверенная длительность и атомарное переименование предшествуют индексации. Ограничения Free/Plus/Pro/Pro Max составляют 2/5/7/10 с. Авторитетная проверка тарифа остаётся на сервере.
3. Для эффекта Media3 рендерит временную копию. До замены копия оригинала проверяется по длине, синхронизируется и атомарно переименовывается в .mp4.original. При ошибке оригинал остаётся в исходном пути. Плеер по выбору читает локальный оригинал. Дополнительный объём равен размеру исходника. Существующие обработанные файлы без оригинала восстановить невозможно.
4. WorkManager проверяет владельца, сеть и очередь SQLite. Восемь попыток на задачу с экспоненциальной задержкой от 30 с. Ключ запроса хранится с моментом. После исчерпания попыток нужна повторная синхронизация. Не очищать каталог при сбое. Превью ограничены LRU 8 МиБ и двумя декодерами.
5. API проверяет аутентификацию, членство, блокировки и лимиты. Доставка FCM начинается отдельно от подтверждения связи момента с комнатой. Сервер не участвует в будильнике.

## Инвентаризация

Файлы ниже перечислены по исходникам ui. Общая тема достигает всех ветвей MaterialTheme. Уровень покрытия экранов различен. Ручная проверка каждого состояния не завершена.

Маршруты — Комнаты, Подписки, Создать, Мои комнаты, Поиск, Профиль, Архив, Календарь, Капсулы, Момент, Комната, Просмотр, Советы, Обновления, Тарифы, Модерация.

- AgeEligibility.kt — вспомогательная логика
- ArchiveDays.kt — вспомогательная логика
- ArchiveMomentMedia.kt — ArchiveMomentPreview, ArchiveMomentPlayer
- AuthScreen.kt — AuthScreen, ProfileAuthSection
- CameraScreen.kt — CameraScreen
- CapsulesScreen.kt — CapsulesScreen, LocalCapsulesSection, LocalCapsuleCreateDialog
- Compliance.kt — ProfileBirthDate, ConsentScreen, FirstRunPanel
- CustomEmojiManager.kt — CustomEmojiManager
- DayMovie.kt — DayMovieCard
- ExtrasScreens.kt — ShootingTipsScreen, ChangelogScreen, MomentoReferralCard
- GuestHomeScreen.kt — GuestCatalog, InterestChips, ColumnScope
- LegalLinks.kt — MomentoLegalLink, MomentoPrivacyPolicyLink, MomentoLegalSection
- LifeCalendarScreen.kt — LifeCalendarScreen
- LiveHomeScreen.kt — LiveHomeScreen, SubscriptionsPlaceholderScreen, RoomOrbits
- MomentoApp.kt — MomentoApp, HomeScreen, ArchiveScreen, SpacesScreen, SimpleScreen, SectionTitle, EmptyCard
- MomentoDepth.kt — RoomCoverArtwork, TactileDisc
- MomentoDesign.kt — MomentoNavigationBar, MomentoSectionTitle, MomentoInfoCard, MomentoPrimaryAction, MomentoStatePanel, MomentoRoomTile, MomentoRecordingStatus, MomentoReminderPolicyCard, MomentoReminderSettingsCard, MomentoScreenHeading, MomentoStoryRing, MomentoSimpleEmptyState, MomentoInterestChips, OrbitCover
- MomentoExtras.kt — MomentoNotificationSettings, WeekMovieCard, QuietHour
- MomentoSocial.kt — MomentoInviteCard, MomentoJoinByCode, MomentoExchangeCard, MomentoFilterChips
- MomentoVisuals.kt — MomentoRecordProgressRing, MomentoShimmerCard, MomentoStoryRing, MomentoStreakBadge, MomentoConfettiBurst, MomentoEmptyState, MomentoGradientBanner, MomentoLiveDot
- ProfileExperience.kt — ProfileExperience, ProfileWeekChart, MomentoProfileStatsCard, StatCell, MomentoProfilePrivacyCard, MomentoProfileExportCard, MomentoProfileIdentityCard, MomentoProfileAchievementsCard, MomentoYearInMoments
- RoomCarousel.kt — RoomCarousel, carouselMotionReduced
- RoomFilmDialog.kt — RoomFilmDialog
- RoomMomentsScreen.kt — RoomMomentsScreen, RoomVlogPlayer, RemoteMomentPlayerDialog
- RoomPinnedMomentsDialog.kt — RoomPinnedMomentsDialog
- RoomRolesDialog.kt — RoomRolesDialog, MemberRoleRow
- RoomsExperience.kt — RoomsDiscoveryScreen, MyRoomsScreen, RoomDraftCard, RoomSearchScreen, CreateRoomScreen
- RuStoreSubscriptionScreen.kt — RuStoreSubscriptionScreen
- SafetyModerationScreen.kt — SafetyModerationScreen
- SubscriptionsScreen.kt — SubscriptionsScreen, PublicRoomScreen
- VideoAvatarSection.kt — VideoAvatarSection
- theme/Theme.kt — MomentoTheme
