🐺 Memory Plugin — Архитектура v5.1 (актуальная)
1. Назначение

Плагин памяти с FIFO-слоями, векторным поиском (ONNX + SQLite), саморефлексией и гибридным режимом работы (библиотека / движок).
Предназначен для встраивания в приложения (Android, Linux, JVM) как модуль памяти для ИИ-агентов.
2. Структура проекта
text

MemoryPlugin/
├── core/                          # Ядро плагина
│   ├── MemoryCore.kt              # Главный оркестратор
│   ├── NodeManager.kt             # Узлы (создание, поиск, связи)
│   ├── LayerManager.kt            # Перелив (FIFO)
│   ├── HotTracker.kt              # Горячие темы
│   ├── SelfReflection.kt          # Саморефлексия плагина
│   ├── EmbeddingModel.kt          # ONNX + токенизатор
│   └── VectorDatabase.kt          # SQLite для векторов
│
├── storage/                       # Хранилище
│   ├── daily/                     # 7 дней (сырые)
│   ├── weekly/                    # 4 недели (1-я сырая, 2–4 сжатые)
│   ├── quarters/                  # 4 недели (сжатые, векторы в SQLite)
│   ├── archive/                   # 12 месяцев (бессрочно)
│   ├── nodes/                     # JSON-узлы
│   ├── profile/
│   │   ├── user/                  # Профиль пользователя
│   │   └── plugin/                # Профиль плагина
│   ├── hot/                       # Горячие темы
│   └── vectors.db                 # SQLite (векторы)
│
├── plugins/                       # Расширения (заглушки)
└── config/                        # Конфигурация

3. Компоненты и их взаимодействие
text

┌─────────────────────────────────────────────────────────────────────┐
│                        MemoryCore (оркестратор)                    │
│  – init() – запускает все модули                                   │
│  – save() – сохраняет текст → daily + узел + вектор               │
│  – search() – гибридный поиск: векторный → ключевые слова → weekly│
│  – getMemoryStats() – статистика (включая количество векторов)    │
│  – фоновые задачи: перелив, горячие темы, саморефлексия           │
└─────────────────────────────────────────────────────────────────────┘
          │                    │                    │
          ▼                    ▼                    ▼
┌──────────────────┐ ┌──────────────────┐ ┌──────────────────────────┐
│  NodeManager     │ │  LayerManager    │ │  VectorDatabase          │
│  – createNode()  │ │  – checkRollover│ │  – saveVector()          │
│  – searchByKeyword│ │  – daily→weekly │ │  – searchByVector()      │
│  – getNode()     │ │  – weekly→quarters│ │  – getVectorCount()     │
│  – getAllNodes() │ │  – quarters→archive│ │  – cosineSimilarity()   │
└──────────────────┘ └──────────────────┘ └──────────────────────────┘
          │                    │                    │
          └────────────────────┼────────────────────┘
                               ▼
                    ┌──────────────────────────┐
                    │  EmbeddingModel (ONNX)   │
                    │  – encode(text) → vector │
                    │  – vocab.txt (BERT)      │
                    └──────────────────────────┘

4. FIFO-слои (перелив памяти)
Слой	Количество	Что хранит	Сжатие
Daily	7 дней	Сырые диалоги (полный текст)	❌ Нет
Weekly	4 недели	1-я — сырая, 2–4 — сжатые	✅ (вода отсечена)
Quarters	4 недели	Сжатые, векторы остаются в SQLite	✅ (текст → архив)
Archive	12 месяцев	Текст + узлы, векторы не сохраняются	✅ (только узлы)

Принцип:

    При добавлении 8-го daily-файла — самый старый уходит в weekly-накопитель.

    Когда в накопителе 7 дней — упаковываются в неделю.

    При превышении 4 weekly — самые старые сжимаются и уходят в quarters.

    При превышении 4 quarters — текст уходит в архив, векторы остаются в SQLite.

5. Векторный поиск (ONNX + SQLite)
5.1. Модель

    Формат: ONNX (квантованная Q8, ~23 МБ)

    Модель: all-MiniLM-L6-v2

    Токенизатор: BERT (vocab.txt, 30522 токена)

5.2. Приоритет поиска

    Векторный поиск (по смыслу) — через SQLite (косинусное сходство > 0.5)

    По ключевым словам — по JSON-узлам

    По weekly — текущая сырая неделя

5.3. Хранение

    Векторы хранятся в SQLite (storage/vectors.db)

    Таблица: vectors (id, node_id, vector BLOB, timestamp)

    Векторы сохраняются при создании каждого узла

5.4. Косинусное сходство
kotlin

fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
    // стандартная формула: dot(a,b) / (norm(a) * norm(b))
}

6. Параллельные корутины
Корутина	Задача	Диспетчер
main	save(), search(), getMemoryStats()	Dispatchers.Default
IO	Запись файлов (daily, узлы)	Dispatchers.IO
CPU	ONNX (EmbeddingModel.encode())	Dispatchers.Default
Фоновая 1	Перелив (LayerManager) — каждые 30 мин	Dispatchers.Default
Фоновая 2	Горячие темы (HotTracker) — каждые 6 ч	Dispatchers.Default
Фоновая 3	Саморефлексия (SelfReflection) — раз в сутки	Dispatchers.Default

Ошибки изолированы — SupervisorJob.
7. Профили
7.1. Профиль пользователя (storage/profile/user/)

    preferences.json — стиль общения, тон, частые темы

    patterns.json — повторяющиеся запросы, поведенческие паттерны

    context.json — работа, навыки, знания, жизненный контекст

7.2. Профиль плагина (storage/profile/plugin/)

    identity.json — кто я, что умею, ограничения

    evolution.json — история изменений, изученное поведение

    self_awareness.json — сильные и слабые стороны, слепые зоны

8. Гибридный режим
Режим	Описание
Библиотека	Встраивается в приложение (JAR/AAR). Вызов через API.
Движок	Запускается как отдельный процесс с фоновыми задачами.
9. Технологический стек
Компонент	Технология
Язык	Kotlin (Multiplatform)
ONNX	ONNX Runtime 1.22.0
SQLite	sqlite-jdbc 3.46.1.0
Корутины	kotlinx-coroutines 1.8.0
Сборка	Gradle + ShadowJar
Модель	all-MiniLM-L6-v2 (Q8, ~23 МБ)
10. Обработка ошибок

    EmbeddingModel — падает, если модель или словарь не найдены.

    VectorDatabase — создаёт таблицу при инициализации.

    NodeManager — сохраняет узел и вектор; если вектор не сохранился — лог ошибки.

    MemoryCore — все фоновые задачи обёрнуты в try-catch.



