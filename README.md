# MOMENTO

MOMENTO — видеодневник на Expo, React Native и TypeScript для Android, iOS и веба. Все экраны находятся в `src/app`. Нативная интеграция находится в `modules` и платформенных адаптерах. Expo генерирует папки `android/` и `ios/` из `app.json`.

```sh
npm ci
npm run start
npm run typecheck
npm run export:web
npm run export:android
```

[Сборка Android](BUILD_ANDROID.md) · [Нативный экспорт](docs/NATIVE-EXPORT.md) · [Клиент и Supabase](docs/EXPO-APP.md) · [Сервер](backend/README.md)

Прежний самостоятельный Android-проект доступен в истории Git. [Архив исходников Kotlin](https://github.com/dzb2hv55bg-ship-it/AnnGray/tree/2dcdad4/app)

## MOMENTO — галерея Expo

SVG 393×852 получены из веб-рендера Expo. Заполненные примеры используют демонстрационные фотографии. Камера и плеер показаны в веб-состояниях без живого видео.

![Дизайн-система и иконки](docs/previews/00-design-system-and-icons.svg)

### Светлая тема

![Дневник](docs/previews/01-diary.svg)
![Камера](docs/previews/02-camera.svg)
![Камера с палитрой фильтров](docs/previews/12-camera-filters.svg)
![Демонстрация записи](docs/previews/13-camera-recording.svg)
![Комнаты](docs/previews/03-rooms.svg)
![Профиль](docs/previews/04-profile.svg)
![Напоминание и настройки](docs/previews/17-profile-settings.svg)
![Моменты дня](docs/previews/05-player-empty.svg)
![Заполненный дневник](docs/previews/06-diary-filled.svg)
![Плеер — первый момент](docs/previews/07-player-slide-1.svg)
![Плеер — второй момент](docs/previews/08-player-slide-2.svg)
![Плеер — третий момент](docs/previews/09-player-slide-3.svg)
![Комната с серией клипов](docs/previews/10-room-series.svg)
![Плеер комнаты с демонстрацией реакции](docs/previews/11-room-player.svg)
![Подборка моментов дня](docs/previews/14-day-recap.svg)
![Звук подборки](docs/previews/16-recap-audio.svg)
![Подборка комнаты и реакции](docs/previews/15-room-recap.svg)

### Тёмная тема

![Дневник](docs/previews/01-diary-dark.svg)
![Камера](docs/previews/02-camera-dark.svg)
![Камера с палитрой фильтров](docs/previews/12-camera-filters-dark.svg)
![Демонстрация записи](docs/previews/13-camera-recording-dark.svg)
![Комнаты](docs/previews/03-rooms-dark.svg)
![Профиль](docs/previews/04-profile-dark.svg)
![Напоминание и настройки](docs/previews/17-profile-settings-dark.svg)
![Моменты дня](docs/previews/05-player-empty-dark.svg)
![Заполненный дневник](docs/previews/06-diary-filled-dark.svg)
![Плеер — первый момент](docs/previews/07-player-slide-1-dark.svg)
![Плеер — второй момент](docs/previews/08-player-slide-2-dark.svg)
![Плеер — третий момент](docs/previews/09-player-slide-3-dark.svg)
![Комната с серией клипов](docs/previews/10-room-series-dark.svg)
![Плеер комнаты с демонстрацией реакции](docs/previews/11-room-player-dark.svg)
![Подборка моментов дня](docs/previews/14-day-recap-dark.svg)
![Звук подборки](docs/previews/16-recap-audio-dark.svg)
![Подборка комнаты и реакции](docs/previews/15-room-recap-dark.svg)
