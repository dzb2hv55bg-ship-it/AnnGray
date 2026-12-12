# Сборка MOMENTO для Android

MOMENTO собирается из одного Expo-проекта. Android Gradle Wrapper и нативный проект создаются в `android/` через Expo prebuild.

## Локальная сборка

Понадобятся Node.js 22, JDK 17, Android SDK и Android SDK Command-line Tools. Установите NDK отдельным процессом до запуска Gradle, чтобы установка NDK и компиляция не расходовали память одновременно.

```sh
sdkmanager 'platforms;android-36' 'build-tools;36.0.0' 'ndk;27.1.12297006'
npm ci
npx expo prebuild --platform android --no-install
cd android
./gradlew :app:assembleDebug --console=plain
```

Отладочный APK создаётся в `android/app/build/outputs/apk/debug/app-debug.apk` после успешной сборки. Для запуска отладочной версии нужен Metro. Для автономного тестового APK используйте профиль EAS `preview`.

Плагин `plugins/with-android-build-resources.js` выставляет для Gradle heap 1536 МиБ, metaspace 384 МиБ и два воркера. Параллельная конфигурация проектов выключена. Kotlin компилируется в процессе Gradle. Для локальной проверки одной архитектуры можно передать `-PreactNativeArchitectures=arm64-v8a`.

## EAS и CI

После подключения Expo-проекта запускайте `npx eas-cli build --platform android --profile preview`. В `eas.json` для Android используется образ Expo SDK 54 и класс ресурсов `large`. Профиль `preview` собирает APK для внутренней установки, `production` использует стандартный формат релизной сборки EAS.

В GitHub Actions задача **MOMENTO Expo Android** устанавливает NDK перед запуском Gradle и собирает debug APK в сгенерированном каталоге. Ветка продолжает проверять TypeScript и экспорт Metro отдельно. Подключение FFmpeg и разрешения медиатеки описаны в [инструкции нативного экспорта](docs/NATIVE-EXPORT.md).
