🐺 M.P.E.H. — Memory Plugin/Engine-Hybrid

Гибридный движок памяти для ИИ-агентов

M.P.E.H. (произносится «эмпейч») — это встраиваемый модуль памяти с иерархическим хранением, векторным поиском (ONNX + SQLite), саморефлексией и гибридным режимом работы (библиотека / движок).

    Работает на Android, Linux, Windows, macOS (JVM 17+).

📦 Основные возможности
Возможность	Описание
🧠 Иерархическая память	Daily (7 дней) → Weekly (4 недели) → Quarters → Archive
🔍 6 видов поиска	Векторный, по ключевым словам, по узлам, по дате, гибридный, по обстоятельствам
📊 Векторный поиск	ONNX (all-MiniLM-L6-v2) + SQLite, косинусное сходство
🧩 Узлы (Nodes)	Логические цепочки: ситуация → варианты → вывод → планы
👤 Профили	Пользовательский + профиль плагина (саморефлексия)
🔥 Горячие темы	Отслеживание частоты упоминаний (≥5 раз за неделю)
🔄 FIFO-перелив	Автоматическое сжатие и архивация без потери смысла
🧠 Саморефлексия	Анализ паттернов и эволюция плагина
🎯 Гибридный режим	Работает как библиотека (JAR/AAR) или как автономный движок
🚀 Быстрый старт
1. Сборка
bash

cd /home/data/plugins/MemoryPlugin
./gradlew clean build

2. Запуск (как движок)
bash

java -jar build/libs/memory-plugin-fat.jar

3. Использование как библиотеки
kotlin

val memory = MemoryCore("/path/to/storage")
memory.init()

// Сохранить диалог
memory.save("Сегодня смотрел Ducato для работы")

// Поиск по смыслу
val results = memory.search("Ducato")

📁 Структура проекта
text

MemoryPlugin/
├── core/                # Ядро плагина
├── storage/             # Хранилище (daily, weekly, nodes, vectors.db)
├── plugins/             # Расширения (заглушки)
├── config/              # Конфигурация
├── docs/                # Полная документация
│   ├── ARCHITECTURE.md
│   ├── api_reference.md
│   ├── ROADMAP.md
│   ├── VECTORS.md
│   └── CONNECTIVITY.md
├── build.gradle.kts
└── README.md

🔧 Системные требования
Компонент	Минимальная версия
Java / JVM	17+
Android	API 21+
ONNX Runtime	1.22.0 (подтягивается автоматически)
SQLite	Встроена в JVM / Android
📚 Документация

Полная документация находится в папке docs/:

    ARCHITECTURE.md — внутреннее устройство

    api_reference.md — API-методы и форматы

    ROADMAP.md — дорожная карта

    VECTORS.md — векторный поиск

    CONNECTIVITY.md — подключение и порты

🛠️ Технологический стек
Компонент	Технология
Язык	Kotlin (Multiplatform)
ONNX	ONNX Runtime 1.22.0
SQLite	sqlite-jdbc 3.46.1.0
Корутины	kotlinx-coroutines 1.8.0
Сборка	Gradle + ShadowJar
Модель	all-MiniLM-L6-v2 (Q8, ~23 МБ)
📄 Лицензия

M.P.E.H. распространяется под лицензией AGPLv3 с дополнительными условиями.
Подробнее см. в файле LICENSE.
👤 Автор

Ivan (Ostaptsov)
Создано для использования в автомобильном ассистенте ИванКлав и как самостоятельный движок памяти для ИИ-агентов.
🌟 Благодарности

    Вдохновение — народные поговорки и человеческая память

    Код — Kotlin, ONNX Runtime, SQLite



