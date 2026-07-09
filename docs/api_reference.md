🐺 API Reference — Memory Plugin v2.0
1. Входы (API)
1.1. Сохранение
save(text: String): Status

Сохраняет сырой текст в дневной слой (daily). Текст записывается в файл storage/daily/YYYY-MM-DD.md, создаётся узел (Node) и вычисляется вектор через ONNX.
Параметр	Тип	Обязательный
text	String	✅

Возвращает: Status (success/error)
save(text: String, metadata: Map<String, String>): Status

Сохраняет текст с метаданными (время, обстоятельства, предшествующий диалог).
Параметр	Тип	Обязательный
text	String	✅
metadata	Map<String, String>	❌

Возвращает: Status
saveFile(path: String): Status

Сохраняет содержимое файла в память. Путь может быть абсолютным или относительным (относительно basePath). Если файл не найден — возвращает error.
Параметр	Тип	Обязательный
path	String	✅

Возвращает: Status
1.2. Поиск
search(query: String): List<Record>

Гибридный поиск: сначала векторный (по смыслу), затем по ключевым словам и по weekly (текущая сырая неделя).
Параметр	Тип	Обязательный
query	String	✅

Возвращает: List<Record>
searchByDate(date: String): List<Record>

Ищет записи за конкретную дату в daily-слое.
Параметр	Тип	Обязательный
date	String (yyyy-MM-dd)	✅

Возвращает: List<Record>
searchByVector(vector: FloatArray): List<Record>

Ищет по вектору (косинусное сходство, порог > 0.5). Возвращает узлы с указанием similarity.
Параметр	Тип	Обязательный
vector	FloatArray	✅

Возвращает: List<Record>
searchByNode(nodeId: String): Node

Возвращает полный узел по его ID.
Параметр	Тип	Обязательный
nodeId	String	✅

Возвращает: Node
searchWeb(query: String): List<WebResult> 🆕

Выполняет поиск в интернете через подключённый поисковый API (заглушка, будет в v3.0).
Параметр	Тип	Обязательный
query	String	✅

Возвращает: List<WebResult>
1.3. Управление памятью
summarize(period: String): Status

Сжимает память за указанный период (вызывается автоматически при переливе, но доступно и вручную).
Параметр	Тип	Обязательный
period	"daily" / "weekly" / "quarters"	✅

Возвращает: Status
getHotTopics(): List<String>

Возвращает список горячих тем (частота >= 5 за неделю). Данные хранятся в storage/profile/hot/hot_topics.json.

Возвращает: List<String>
getAllNodes(): List<Node>

Возвращает все узлы из storage/nodes/.

Возвращает: List<Node>
getUserProfile(): UserProfile

Возвращает профиль пользователя (preferences, patterns, context) из storage/profile/user/.

Возвращает: UserProfile
getPluginProfile(): PluginProfile

Возвращает профиль самого плагина (identity, evolution, self_awareness) из storage/profile/plugin/.

Возвращает: PluginProfile
getMemoryStats(): Stats

Возвращает статистику памяти:

    Общее количество узлов

    Количество daily-файлов

    Количество weekly-файлов

    Количество quarters-файлов

    Количество архивных месяцев

    Количество горячих тем

    Количество векторов в SQLite (добавлено)

Возвращает: Stats
exportMemory(): String

Экспортирует всю память в JSON-файл в папку storage/export/.

Возвращает: String (путь к файлу)
deleteNode(id: String): Status

Удаляет узел по ID и соответствующий вектор из SQLite.
Параметр	Тип	Обязательный
id	String	✅

Возвращает: Status
editNode(id: String, data: String): Status

Редактирует узел по ID (новые данные передаются как JSON-строка). Обновляется также вектор (пересчёт через ONNX).
Параметр	Тип	Обязательный
id	String	✅
data	String (JSON)	✅

Возвращает: Status
clearMemory(): Status

Очищает всю память (удаляет daily, weekly, узлы, векторы, профили) — с подтверждением.

Возвращает: Status
1.4. Управление векторами (добавлено)
reindexAll(): Status

Пересчитывает все векторы для существующих узлов. Полезно при смене модели или токенизатора.

Возвращает: Status
getVectorCount(): Int

Возвращает количество векторов, сохранённых в SQLite.

Возвращает: Int
searchSimilar(query: String, limit: Int): List<Record>

Поиск по смыслу с ограничением количества результатов.
Параметр	Тип	Обязательный
query	String	✅
limit	Int	❌ (по умолчанию 10)

Возвращает: List<Record>
2. Выходы (куда идёт результат)
Тип выхода	Назначение	Формат
UI	ИванКлав (чат, голос, редактирование)	JSON / MD
API	Внешние системы	JSON
WEB	Веб-интерфейс (заглушка → v3.0)	HTML / JSON
Экспорт	Выгрузка памяти	MD / JSON
События	Уведомления и подсказки	Push / Боты
Логи	Просмотр работы плагина	LOG
3. Форматы данных
3.1. Узел (Node)
json

{
  "id": "node_001",
  "topic": "Выбор рабочего авто",
  "type": "decision",
  "situation": "Нужно авто для работы",
  "options": [
    {"name": "Ducato", "pros": ["вместительный"], "cons": ["дорого"]}
  ],
  "criteria": ["цена", "надёжность", "назначение"],
  "conclusion": "Нужен фургон для работы",
  "plans": ["после рабочего авто — легковушка"],
  "subtext": {
    "traits": ["экономный", "прагматичный"],
    "knowledge": ["разбирается в дизелях"],
    "needs_now": ["рабочий фургон"],
    "needs_future": ["легковушка для души"]
  },
  "water_removed": ["детали про стоимость установки газа на Tucson"],
  "metadata": {
    "date": "2026-07-01",
    "circumstances": "обсуждали машины для работы",
    "preceded_by": "разговор о ценах на топливо"
  },
  "links": ["node_002"],
  "timestamp": "2026-07-01",
  "hot": false,
  "frequency": 1
}

3.2. UserProfile (профиль пользователя)
json

{
  "preferences": {
    "communication_style": "short, practical",
    "frequent_topics": ["cars", "work", "travel"],
    "tone": "pragmatic, sometimes humorous"
  },
  "patterns": {
    "repeated_requests": [
      {"pattern": "сравнение машин", "count": 12}
    ],
    "behavior": {
      "decision_style": "weighs pros and cons",
      "typical_time": "evening"
    }
  },
  "context": {
    "work_history": [
      {"role": "водитель", "industry": "логистика", "years": "..."}
    ],
    "skills": [
      {"name": "работа с инструментом", "level": "high"}
    ],
    "knowledge_areas": ["дизельные двигатели"],
    "communication_style": {
      "preferred_tone": "прямой, без воды"
    },
    "life_context": {
      "family": "жена, дети",
      "current_goals": "купить фургон"
    }
  }
}

3.3. PluginProfile (профиль плагина)
json

{
  "identity": {
    "purpose": "help user organize memory and find connections",
    "capabilities": ["node search", "vector search", "FIFO overflow", "self-reflection"],
    "limitations": ["doesn't know what happened before first launch"]
  },
  "evolution": {
    "versions": [
      {"date": "2026-07-01", "changes": ["started tracking hot topics"]},
      {"date": "2026-07-10", "changes": ["improved node linking"]}
    ],
    "learned_behaviors": ["now suggests alternatives when searching cars"]
  },
  "self_awareness": {
    "strong_areas": ["node search", "overflow"],
    "weak_areas": ["understanding subtext", "vector search"],
    "blind_spots": ["doesn't notice jokes"],
    "growth_areas": ["improve emotional understanding"]
  }
}

3.4. Record (результат поиска)
json

{
  "id": "node_001",
  "type": "node",
  "topic": "Выбор рабочего авто",
  "source": "/home/data/.../nodes/node_001.json",
  "relevance": "vector",
  "similarity": 0.87
}

3.5. Stats (статистика)
json

{
  "total_nodes": 42,
  "daily_files": 7,
  "weekly_files": 4,
  "quarters_files": 4,
  "archive_months": 12,
  "hot_topics": 3,
  "vectors": 42,
  "last_updated": "2026-07-09T18:48:00Z"
}

4. Статусы (Status)
Статус	Значение
success	Операция выполнена
error	Ошибка выполнения
not_found	Запись не найдена
already_exists	Запись уже существует
permission_denied	Нет прав
pending	Операция в процессе
5. Ошибки
Код	Описание
ERR_001	Неверный формат даты
ERR_002	Узел не найден
ERR_003	Вектор пустой или null
ERR_004	Нет прав на запись
ERR_005	Память переполнена (FIFO)
ERR_006	ONNX Runtime не загружен
ERR_007	SQLite не инициализирован
ERR_008	Web-поиск недоступен



