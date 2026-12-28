# Созвездие · Android

Вектор значка хранится в app/src/main/res/drawable/horizon.xml. Сцену и орбиты строит Constellation.kt. Скрипт ниже копирует значок для старых Android и создаёт адаптивную обёртку. Исторические пейзажи для сайта хранятся отдельно.

## Библиотека «Горизонт»

Исходник scripts/render_art.py. Запуск из корня проекта через python3 scripts/render_art.py. Стандартная библиотека, без моделей и внешних ассетов. Координаты 108×108, SVG viewBox 24 21 60 63. Слои — арка, солнце, дальний хребет, ближний склон и тропа. Цвета и смещение солнца зафиксированы в исходнике.

| Файл | Байт | Назначение |
|---|---:|---|
| design/legacy/dawn.xml | 661 | Архив |
| design/legacy/dusk.xml | 661 | Архив |
| design/legacy/forest.xml | 661 | Архив |
| app/src/main/res/drawable/horizon.xml | 583 | Запуск и значок |
| app/src/main/res/drawable/splash_background.xml | 397 | Запуск и значок |
| app/src/main/res/mipmap-anydpi/momento.xml | 583 | Запуск и значок |
| app/src/main/res/mipmap-anydpi-v26/momento.xml | 198 | Запуск и значок |
| site/art/dawn.svg | 385 | Сайт |
| site/art/dusk.svg | 385 | Сайт |
| site/art/forest.svg | 385 | Сайт |
| site/art/horizon.svg | 385 | Сайт |

RoomCoverArtwork создаёт рельеф на Canvas по хешу названия, OrbitCover накладывает выбранное эмодзи или инициал. Пользовательское видео не обрабатывалось внешними инструментами. Оригинальные векторы проекта без сторонних моделей и платных шрифтов. Перед коммерческим использованием подтвердить права на бренд и окончательные варианты у владельца. Эмодзи отображаются системным шрифтом. Снимки магазина предназначены для внутреннего согласования. Наборы для всех реакций, тарифов и шести кинопресетов не готовы.

## Дополнительные материалы для согласования

Запуск python3 scripts/render_collection.py. Эскизы study показывают четыре палитры, включая нейтральную. Это художественные ориентиры для существующих режимов, цвет Media3 нужно проверять отдельно. Значки и текстура не встроены в APK. Seed текстуры 38. Происхождение и условия те же, что у основных векторов.

| Имя | Поле SVG | Байт |
|---|---|---:|
| design/collection/grain.svg | 0 0 128 128 | 8743 |
| design/collection/milestone.svg | 0 0 160 160 | 594 |
| design/collection/plan.svg | 0 0 160 160 | 580 |
| design/collection/portrait.svg | 0 0 160 160 | 632 |
| design/collection/reaction.svg | 0 0 160 160 | 586 |
| design/collection/study-mono.svg | 0 0 320 400 | 498 |
| design/collection/study-neutral.svg | 0 0 320 400 | 498 |
| design/collection/study-vintage.svg | 0 0 320 400 | 498 |
| design/collection/study-warm.svg | 0 0 320 400 | 498 |
