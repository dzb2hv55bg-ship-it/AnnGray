# Сборка MOMENTO для Android

MOMENTO собирается из одного Expo-проекта. Android Gradle Wrapper и нативный проект создаются в `android/` через Expo prebuild.

## Локальная сборка

Понадобятся Node.js 22, JDK 17, Android SDK и Android SDK Command-line Tools. Установите NDK отдельным процессом до запуска Gradle, чтобы установка NDK и компиляция не расходовали память одновременно.

```sh
sdkmanager 'platforms;android-36' 'build-tools;36.0.0' 'ndk;27.1.12297006'
npm ci
npx expo prebuild --platform android --clean --no-install
cd android
./gradlew :app:assembleRelease --max-workers=2 --console=plain
```

Автономный APK создаётся в `android/app/build/outputs/apk/release/app-release.apk`. JavaScript и ресурсы входят в APK, поэтому приложение запускается без Metro. Локальная и CI-сборки по умолчанию используют отладочный сертификат для тестовой установки.

Для собственной подписи задайте Gradle-свойства `momentoReleaseStoreFile` (абсолютный путь), `momentoReleaseStorePassword`, `momentoReleaseKeyAlias` и `momentoReleaseKeyPassword`. Их можно передать через соответствующие переменные окружения с префиксом `ORG_GRADLE_PROJECT_`. Храните ключ и пароли вне репозитория.

Плагин `plugins/with-android-build-resources.js` выставляет для Gradle heap 1536 МиБ, metaspace 768 МиБ и два воркера. Параллельная конфигурация проектов выключена. Kotlin компилируется в процессе Gradle. Для локальной проверки одной архитектуры можно передать `-PreactNativeArchitectures=arm64-v8a`.

## EAS и CI

После подключения Expo-проекта запускайте `npx eas-cli build --platform android --profile preview`. В `eas.json` для Android используется образ Expo SDK 54 и класс ресурсов `large`. Профиль `preview` собирает APK для внутренней установки, `production` использует стандартный формат релизной сборки EAS.

В GitHub Actions задача **MOMENTO Expo Android** устанавливает NDK перед запуском Gradle и публикует `app-release.apk` в артефакте `momento-expo-release` после проверки подписи, встроенного JS-бандла и аудиоресурсов. Ветка продолжает проверять TypeScript и экспорт Metro отдельно. Подключение FFmpeg и разрешения медиатеки описаны в [инструкции нативного экспорта](docs/NATIVE-EXPORT.md).
