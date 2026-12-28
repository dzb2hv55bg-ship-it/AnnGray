# Отбор источников MOMENTO

База PR #2 — b7549c6. Для всех проектов изучены публичные README и условия использования, сверены HEAD, latest release и до трёх опубликованных GitHub advisory на момент проверки. Пустая выдача не доказывает безопасность. Новые зависимости не устанавливались, инструкции и код внешних проектов не исполнялись. Все строки относятся к справочным материалам, если не указано иное.

## 1. [Leonxlnx/taste-skill](https://github.com/Leonxlnx/taste-skill/tree/033b4aa63209158a6a8dd90c8a20bc2e782efbca)

033b4aa63209158a6a8dd90c8a20bc2e782efbca · v2.6.0 · MIT

Материалы — skills/taste-skill/{SKILL.md,references/compose.md}, taste-copywriting. Advisory — нет в выборке.

Иерархия, короткие подписи, просмотр кадров. Тема, лендинг и сравнение. Внешний агент не запускался.

## 2. [obra/superpowers](https://github.com/obra/superpowers/tree/522986dabe61efd8bee711a6ffe30df679cf6195)

522986dabe61efd8bee711a6ffe30df679cf6195 · v7.1.0 · MIT

Материалы — skills/{test-driven-development,systematic-debugging,verification-before-completion}, .codex-plugin. Advisory — нет в выборке.

Тест до исправления, воспроизведение, проверка CI. Хуки не подключали.

## 3. [di-sukharev/vibe](https://github.com/di-sukharev/vibe/tree/543199dad1b55f3ba7c246f1e3e51734cba85623)

543199dad1b55f3ba7c246f1e3e51734cba85623 · нет latest · Apache-2.0

Материалы — backend/src/{storage/filesystem-signing,outbox/retry-policy}.ts, mobile/{README.md,app.config.js,.maestro/flows/auth-smoke.yaml}. Advisory — нет в выборке.

Приватное хранилище отдельно от сайта, ограничение повторов. Ветка mobile 9aa60e446ec0407accf902339b14bf7488825746 использует другой стек.

## 4. [Comfy-Org/ComfyUI](https://github.com/Comfy-Org/ComfyUI/tree/b893c8950700d42762c6ce08dbd7acf659a384be)

b893c8950700d42762c6ce08dbd7acf659a384be · v0.50.0 · GPL-3.0

Материалы — nodes.py, comfy_extras/nodes_mask.py, execution.py. Advisory — GHSA-rj8c-c4p8-3c5h, GHSA-53g8-45wq-pcv8, GHSA-rvxv-29p8-pxgq.

Последовательность слоёв и параметры генератора векторов. Нет согласованной модели. Внешняя станция не установлена.

## 5. [AUTOMATIC1111/stable-diffusion-webui](https://github.com/AUTOMATIC1111/stable-diffusion-webui/tree/82a973c04367123ae98bd9abdf80d9eda9b910e2)

82a973c04367123ae98bd9abdf80d9eda9b910e2 · v1.10.1 · AGPL-3.0

Материалы — modules/{processing,images,ui}.py. Advisory — нет в выборке.

Сетка вариантов и контроль цвета иллюстраций. Не запускаем сервер или расширения.

## 6. [supabase/supabase](https://github.com/supabase/supabase/tree/53ae7970b4d509c6530cd593f7211a2c494d619e)

53ae7970b4d509c6530cd593f7211a2c494d619e · v1.26.08 · Apache-2.0, компоненты отдельно

Материалы — apps/docs/content/guides/{database/postgres/row-level-security,storage/security/access-control}.mdx. Advisory — нет в выборке.

Сверка RLS и приватного доступа. В PR нет прямого клиента Supabase. Доступ проверяет Node API, SQL из Expo не применялся.

## 7. [n8n-io/n8n](https://github.com/n8n-io/n8n/tree/7ae47e7825c5feaca6e34cdf89c3778280fbe19b)

7ae47e7825c5feaca6e34cdf89c3778280fbe19b · n8n@3.7.6 · Sustainable Use License, отдельные EE-модули

Материалы — packages/nodes-base/nodes/{Webhook/Webhook,Schedule/ScheduleTrigger}.node.ts. Advisory — GHSA-w8hp-vwfm-fppx, GHSA-73vr-6rfj-jg48, GHSA-35pc-7m6h-6c56.

Только проект внутренней автоматизации. Сводка CI по белому списку, без запуска внешнего сервиса.

## 8. [NousResearch/hermes-agent](https://github.com/NousResearch/hermes-agent/tree/96d458858fc04e151990c921428443bd4df6339e)

96d458858fc04e151990c921428443bd4df6339e · v1.1.2 · MIT по LICENSE

Материалы — cron/jobs.py, tools/memory_tool.py. Advisory — GHSA-rfch-f32v-386j, GHSA-jhq9-2fj9-wjvq, GHSA-p22p-9ph6-gmrh.

Контекст и точки возобновления в OPERATIONS и FINAL_REPORT. Не подключаем плагины и фоновые процессы.

## 9. [Snailclimb/JavaGuide](https://github.com/Snailclimb/JavaGuide/tree/3d348f21aa9437001de8c1c8573a9d9c19d3b0f2)

3d348f21aa9437001de8c1c8573a9d9c19d3b0f2 · нет latest · Apache-2.0

Материалы — docs/database/mysql/{mysql-index,transaction-isolation-level}.md. Advisory — нет в выборке.

Индексы по фактическим запросам и порядок операций. Ограничение параллелизма доставки, синтетическая нагрузка.

## 10. [GitHubDaily/GitHubDaily](https://github.com/GitHubDaily/GitHubDaily/tree/5108d021a173c2e53684b39b5972e6c2b2750c71)

5108d021a173c2e53684b39b5972e6c2b2750c71 · нет latest · Явной лицензии не обнаружено

Материалы — README.md, 2023.md, 2024.md. Advisory — нет в выборке.

Только указатель. Поиск по video, SQLite, animation, Skia, Compose, Maestro. Одноимённый AI-проект maestro не является инструментом тестирования.

## 11. [Pythagora-io/gpt-pilot](https://github.com/Pythagora-io/gpt-pilot/tree/9b763fdaf0020c7d8abacc7b58b2b09e57494623)

9b763fdaf0020c7d8abacc7b58b2b09e57494623 · нет latest · FSL-1.1-MIT

Материалы — Только публичные README и LICENSE. Advisory — нет в выборке.

Отклонён. README сообщает о компрометации 24.08.2025–11.06.2026. Только принцип маленьких проверяемых этапов. Нет клонирования, запуска и переноса кода.

## 12. [iOfficeAI/AionUi](https://github.com/iOfficeAI/AionUi/tree/e108b6b56b1a6eb99a00904878d0582f657b2908)

e108b6b56b1a6eb99a00904878d0582f657b2908 · v2.2.2 · Apache-2.0

Материалы — mobile/src/context/WorkspaceContext.tsx, desktop PreviewPanel.tsx. Advisory — нет в выборке.

Раздельные этапы реализации и визуальной приёмки. Матрица маршрутов и отчёт по APK. Не подключаем сторонние модели.

## Приоритет инструментов

1. Оставить AndroidX Compose, Canvas, CameraX, SQLite, Media3 и Compose Test из проекта. Они работают с текущими нативными экранами и не добавляют второй механизм отрисовки.
2. Maestro — кандидат для внешней проверки разных приложений. Сейчас достаточно штатной инструментальной проверки. Lottie, Rive и Filament не добавлены. Для обложек и прогресса хватает Canvas. Замеров альтернативных движков нет.
3. Reanimated, Gesture Handler, Skia RN и SVG RN требуют React Native. Цель PR — Android, SDK Expo и iOS относятся к другому пакету. Клиент supabase-kt без сервиса в этой ветке не нужен.

Проверены первичные карточки, лицензии и даты активности кандидатов. Это не испытания совместимости или производительности.

- [androidx/androidx](https://github.com/androidx/androidx/tree/c54ee84cc15cabf716b790b194f989eb84739d02) · Apache-2.0 · push 2026-12-28
- [androidx/media](https://github.com/androidx/media/tree/c2ad13e8f34b72c4b4bf63bfa0af811e0f129e14) · Apache-2.0 · push 2026-12-24
- [mobile-dev-inc/Maestro](https://github.com/mobile-dev-inc/Maestro/tree/2d18c68ae960da7c12bd37aae3085f3bb397f62d) · Apache-2.0 · push 2026-12-28
- [airbnb/lottie-android](https://github.com/airbnb/lottie-android/tree/05ea92e90381eb8a8ae06855ea2b74f322bebbec) · Apache-2.0 · push 2026-02-15
- [rive-app/rive-android](https://github.com/rive-app/rive-android/tree/237b4e4205b4b53eab9ae9eb0dec3a5d651b45a9) · MIT · push 2026-12-28
- [google/filament](https://github.com/google/filament/tree/e617d5e7de692885c60b940c521f4a9c4eb25e39) · Apache-2.0 · push 2026-12-23
- [software-mansion/react-native-reanimated](https://github.com/software-mansion/react-native-reanimated/tree/7aa72b34baea1157303601b421617f6263dfd87f) · MIT · push 2026-12-26
- [software-mansion/react-native-gesture-handler](https://github.com/software-mansion/react-native-gesture-handler/tree/64dc5f61640e75aeb188acbb401cc459e8e70d00) · MIT · push 2026-12-23
- [wcandillon/react-native-skia](https://github.com/wcandillon/react-native-skia/tree/28bc9bca7c547c1ada7bca6c335731d3f5ed4246) · MIT · push 2026-12-26
- [software-mansion/react-native-svg](https://github.com/software-mansion/react-native-svg/tree/499bf1a54febeeea7b3feaa5d5f22f5557cf7753) · MIT · push 2026-12-25
- [expo/expo](https://github.com/expo/expo/tree/ff1e2f026119a51c9a15418a04678301fb890d53) · MIT · push 2026-12-28
- [supabase/supabase-kt](https://github.com/supabase/supabase-kt/tree/a5afc08ae792fa2a70179a23c8a890cddabe29e9) · MIT · push 2026-12-23
