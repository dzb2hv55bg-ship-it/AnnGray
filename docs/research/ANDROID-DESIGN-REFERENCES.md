# Исследование интерфейса MOMENTO

| Источник | Изученный подход | Применение |
| --- | --- | --- |
| [awesome-design](https://github.com/awelist/awesome-design) | Визуальный приоритет и типографика | Дата и основное действие в строке воспоминания |
| [Awesome Design Tools](https://github.com/goabstract/Awesome-Design-Tools) | Проверки доступности | Проверка контраста текста и смысловая разметка |
| [awesome-android-ui](https://github.com/wasabeef/awesome-android-ui) | Каталог компонентов Compose | Действия и списки на уже используемых компонентах |
| [awesome-design-md](https://github.com/VoltAgent/awesome-design-md) | Роли цвета, геометрия, правила компонентов | Единые роли светлой и тёмной тем, токены MOMENTO |
| [UI UX Pro Max](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) | Контраст 4,5:1 для обычного текста, адаптивность | Более тёмный светлый акцент, перенос фильтров |
| [Appllama Skills](https://github.com/Appllama/appllama-skills) | Чёткая иерархия мобильного экрана и главное действие | Доступное действие просмотра, прокручиваемая шапка календаря |

Из этих источников адаптированы принципы. Код, графика и зависимости сторонних проектов в приложение не включены.

## Дополнительные ссылки

| Источник | Роль в проекте |
| --- | --- |
| [Tamagui](https://github.com/tamagui/tamagui), [gluestack-ui](https://github.com/gluestack/gluestack-ui), [React Native Reusables](https://github.com/founded-labs/react-native-reusables) | Библиотеки других платформ. Принцип общей конфигурации компонентов применим к Compose |
| [React Native Paper](https://github.com/callstack/react-native-paper) | Справочник по ролям Material и компактным действиям; в MOMENTO используются Compose Material 3 IconButton |
| [GetWidget](https://github.com/ionicfirebaseapp/getwidget), [Flutter UI Challenges](https://github.com/lohanidamodar/flutter_ui_challenges) | Примеры компоновки Flutter; экран воспроизведения оставляет максимум пространства видео |
| [Lucide](https://github.com/lucide-icons/lucide) | Понятные пиктограммы в едином стиле; предыдущий и следующий клип и звук теперь обозначены иконками существующей библиотеки Material с подписями для TalkBack |
| [create-expo-stack](https://github.com/roninoss/create-expo-stack), [rn.new](https://rn.new) | `rn-new` подтверждён как средство запуска генератора Expo. Текущий проект уже собирается Gradle |
| [awesome-cursorrules](https://github.com/PatrickJS/awesome-cursorrules) | Каталог конфигурации редактора |
| [Figma Context MCP](https://github.com/GLips/Figma-Context-MCP), [Context7](https://github.com/upstash/context7) | Инструменты получения макетов и документации, вне исполняемого приложения |

Appllama Skills и awesome-design-md приведены в первой таблице.
