🌐 Подключение к Memory Plugin (Connectivity)
1. Режимы работы
Режим	Описание	Использование
Библиотека (JAR/AAR)	Встраивается в приложение	Для Android / JVM проектов
Движок (Engine)	Запускается как отдельный процесс	Для внешнего доступа через API
2. Внутренние компоненты (порты и протоколы)

    Важно: Плагин не поднимает автоматически HTTP/WebSocket-сервер. Для внешнего доступа его нужно встроить в приложение с собственным API-слоем или использовать как библиотеку.

Компонент	Тип	Порт (по умолчанию)	Протокол
MemoryCore	Локальный (внутри процесса)	—	Kotlin API
VectorDatabase	Локальный (SQLite)	—	JDBC
Шлюз 1 (UI)	Внешний (должен быть реализован)	8080 (пример)	HTTP/REST
Шлюз 2 (запасной)	Внешний (заглушка, v3.0)	8081 (пример)	HTTP/REST
3. Как подключиться
3.1. Как библиотека (JAR)

Подключи JAR в свой проект и вызывай методы напрямую:
kotlin

val memory = MemoryCore("/path/to/storage")
memory.init()

// Сохранить
memory.save("Текст диалога")

// Найти
val results = memory.search("Ducato")

3.2. Как движок (через собственный API-слой)

Плагин не предоставляет HTTP-сервер из коробки. Тебе нужно создать обёртку, например:
kotlin

// Пример: Ktor или Spring Boot
fun main() {
    val memory = MemoryCore("/path/to/storage")
    memory.init()

    embeddedServer(Netty, port = 8080) {
        routing {
            post("/save") {
                val text = call.receiveText()
                memory.save(text)
                call.respondText("OK")
            }
            get("/search") {
                val query = call.request.queryParameters["q"] ?: ""
                val results = memory.search(query)
                call.respond(results)
            }
        }
    }.start(wait = true)
}

3.3. Для Android (AAR)

Подключи плагин как модуль в проект Android и вызывай из MainActivity или Service:
kotlin

val memory = MemoryCore(context.filesDir.absolutePath + "/memory")
memory.init()

4. Структура хранилища
Путь	Назначение
storage/daily/	Ежедневные логи (MD)
storage/weekly/	Недельные сводки
storage/quarters/	Квартальные архивы
storage/archive/	Годовой архив
storage/nodes/	JSON-узлы
storage/profile/user/	Профиль пользователя
storage/profile/plugin/	Профиль плагина
storage/vectors.db	SQLite с векторами
5. Переменные окружения (опционально)
Переменная	Описание	Значение по умолчанию
MEMORY_BASE_PATH	Корневая папка плагина	/home/data/plugins/MemoryPlugin
ONNX_MODEL_PATH	Путь к модели	src/main/resources/model-quant.onnx
VOCAB_PATH	Путь к словарю	src/main/resources/vocab.txt
6. Примеры подключения
6.1. Локальный запуск (через JAR)
bash

java -jar build/libs/memory-plugin-fat.jar

6.2. Использование из Python (через JNI или HTTP-обёртку)
python

import requests

memory_url = "http://localhost:8080"

# Сохранение
requests.post(f"{memory_url}/save", data="Сегодня смотрел Ducato")

# Поиск
response = requests.get(f"{memory_url}/search?q=Ducato")
print(response.json())

7. Требования к окружению
Требование	Минимальная версия
Java / JVM	17+
Android	API 21+
SQLite	Встроена в JVM / Android
ONNX Runtime	1.22.0
8. Схема подключения
text

┌───────────────────────────────────────────────────────────────┐
│                      ВНЕШНЕЕ ПРИЛОЖЕНИЕ                      │
│  (ИванКлав, веб-сервис, бот, Python-скрипт)                 │
│                                                               │
│  ┌─────────────────────────────────────────────────────────┐ │
│  │  Ваш API-слой (HTTP, WebSocket, CLI)                  │ │
│  └─────────────────────────────────────────────────────────┘ │
│                              │                                │
│                              ▼                                │
│  ┌─────────────────────────────────────────────────────────┐ │
│  │                  Memory Plugin (ядро)                  │ │
│  │  MemoryCore → NodeManager → VectorDatabase → ONNX      │ │
│  └─────────────────────────────────────────────────────────┘ │
│                              │                                │
│                              ▼                                │
│  ┌─────────────────────────────────────────────────────────┐ │
│  │  storage/ (daily, weekly, nodes, vectors.db)           │ │
│  └─────────────────────────────────────────────────────────┘ │
└───────────────────────────────────────────────────────────────┘

9. Дополнительные возможности
Возможность	Описание
Гибридный режим	Может работать как библиотека или как движок
Смена модели	Любая ONNX-модель с совместимым входом
Резервное копирование	Экспорт памяти через exportMemory()
Саморефлексия	Автоматический анализ работы плагина



