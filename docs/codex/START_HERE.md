# Codex: продолжение MOMENTO

Дата снимка: 2026-12-26. Репозиторий [AnnGray](https://github.com/dzb2hv55bg-ship-it/AnnGray), ветка `work/momento-core-foundation-2026-12`, [PR #2](https://github.com/dzb2hv55bg-ship-it/AnnGray/pull/2) (draft, base main). Версия Android 0.54.3, versionCode 37, applicationId ru.momento.app. Не новый проект.

## Запуск работы
1. В Codex выбрать существующий репозиторий AnnGray и указанную ветку, а не main. Если существующий сеанс использует другой checkout, проверить его незакоммиченные изменения; не перезаписывать.
2. Если работа локально, в новом каталоге:
```bash
git clone https://github.com/dzb2hv55bg-ship-it/AnnGray.git
cd AnnGray
git switch work/momento-core-foundation-2026-12
git status --short --branch
git log -1 --oneline
```
   Если clone уже есть, сначала git status и git fetch origin; обновлять только fast-forward при чистой рабочей копии. В cloud Codex с уже подготовленным repo clone не нужен.
3. Прочитать [AGENTS.md](../../AGENTS.md), [PRODUCT.md](PRODUCT.md), [ENGINEERING.md](ENGINEERING.md), [SOURCES.md](SOURCES.md), проверить фактическое состояние HEAD/CI и выбрать первый незакрытый технический пункт.
4. Для проверки: Node 22+, npm ci в backend, npm test, npm run check, root python3 scripts/verify_project.py. Для PostgreSQL использовать отдельную тестовую базу и существующие CI/scripts; FFmpeg/ffprobe нужны для media validation. Для Android JDK 17, SDK 37, Gradle 9.3.1; точные команды в AGENTS.md и [BUILD_ANDROID.md](../../BUILD_ANDROID.md).
5. Сервер: [backend/DEPLOYMENT.md](../../backend/DEPLOYMENT.md). Реальное HTTPS API, OAuth/OTP, FCM и RuStore требуют конфигурации. Не подставлять фиктивные данные и не публиковать секреты.
6. Материалы, не включенные в Git, собственник предоставляет Codex отдельно в приватном окружении. Не считать их автоматически доступными.

## Первый запрос для существующего чата Codex
> Продолжай MOMENTO из рабочей ветки work/momento-core-foundation-2026-12. Прочитай AGENTS.md и docs/codex/START_HERE.md, все связанные документы и текущий HEAD. Проверь последний CI, не откатывай существующую работу и не сливай PR #2. Выполни ближайший незакрытый пункт инженерного плана с реальными изменениями и тестами; обнови статус и покажи commit, тесты, оставшиеся риски. Не пересоздавай проект.

## Как сохранять контекст
- Git является долговременным источником проектных решений для новых сессий; чат и приватная библиотека не синхронизируются автоматически.
- PRODUCT — требования и конфликты; ENGINEERING — состояние и приемка; SOURCES — происхождение и доступность. Старые документы не удалены; при изменении решения укажите дату, источник и что заменено. Изменение кода должно сопровождаться конкретным доказательством.
