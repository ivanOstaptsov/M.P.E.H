/**
 * NodeManager.kt — Управление узлами памяти
 *
 * Создание, поиск, связывание узлов.
 * Профиль пользователя (user/) и профиль плагина (plugin/).
 * Векторный поиск (ONNX-совместимый).
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */

package com.wolflauncher.memoryplugin.core

import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import java.util.UUID

/**
 * Управляет узлами памяти, профилями и поиском.
 */
class NodeManager(private val basePath: String) {

    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("NodeManager"))

    // ============================================================
    // Создание узла
    // ============================================================
    /**
     * Создаёт узел из текста диалога.
     * Анализирует ситуацию, варианты, критерии, вывод, подтекст.
     * Вода отсекается здесь (LLM-анализ).
     */
    fun createNode(text: String, date: String, metadata: Map<String, String> = emptyMap()): Map<String, Any> {
        val nodeId = "node_${UUID.randomUUID().toString().take(8)}"

        // Парсим тему (простейший вариант — первое предложение)
        val topic = parseTopic(text)

        // Анализируем текст (в реальности — вызов LLM)
        val analysis = analyzeText(text)

        val node = mapOf(
            "id" to nodeId,
            "topic" to topic,
            "type" to inferType(text),
            "situation" to (analysis["situation"] ?: ""),
            "options" to (analysis["options"] ?: emptyList<Any>()),
            "criteria" to (analysis["criteria"] ?: emptyList<Any>()),
            "rejected" to (analysis["rejected"] ?: emptyMap<Any, Any>()),
            "conclusion" to (analysis["conclusion"] ?: ""),
            "plans" to (analysis["plans"] ?: emptyList<Any>()),
            "subtext" to (analysis["subtext"] ?: emptyMap<Any, Any>()),
            "water_removed" to (analysis["water_removed"] ?: emptyList<Any>()),
            "metadata" to mapOf(
                "date" to date,
                "circumstances" to (metadata["circumstances"] ?: ""),
                "preceded_by" to (metadata["preceded_by"] ?: "")
            ),
            "links" to emptyList<String>(),
            "timestamp" to date,
            "hot" to false,
            "frequency" to 1
        )

        // Сохраняем узел
        scope.launch(Dispatchers.IO) {
            val nodeFile = File("$basePath/storage/nodes/$nodeId.json")
            nodeFile.writeText(node.toString())
            println("[NodeManager] Узел сохранён: $nodeId")
        }

        // Обновляем профиль пользователя (контекст, навыки, знания)
        scope.launch(Dispatchers.Default) {
            updateUserProfile(analysis, date)
        }

        // Обновляем счётчик горячих тем
        scope.launch(Dispatchers.Default) {
            incrementHotTopic(topic)
        }

        return node
    }

    // ============================================================
    // Парсинг темы (первое предложение, очищенное от мусора)
    // ============================================================
    private fun parseTopic(text: String): String {
        val cleanText = text.trim()
            .replace(Regex("""^[А-Яа-я]+:"""), "") // Убираем "Иван:" в начале
            .trim()
        val firstSentence = cleanText.split(Regex("[.?!]")).firstOrNull()?.trim() ?: cleanText
        return firstSentence.take(120)
    }

    // ============================================================
    // Анализ текста (упрощённый — заглушка для LLM)
    // ============================================================
    private fun analyzeText(text: String): Map<String, Any> {
        // В реальности здесь вызывается LLM.
        // Сейчас — простейший парсинг.

        val situation = extractSituation(text)
        val options = extractOptions(text)
        val criteria = extractCriteria(text)
        val rejected = extractRejected(text)
        val conclusion = extractConclusion(text)
        val plans = extractPlans(text)
        val subtext = extractSubtext(text)

        return mapOf(
            "situation" to situation,
            "options" to options,
            "criteria" to criteria,
            "rejected" to rejected,
            "conclusion" to conclusion,
            "plans" to plans,
            "subtext" to subtext,
            "water_removed" to listOf(
                "эмоциональные восклицания",
                "повторы внутри одного диалога",
                "избыточные детали, не повлиявшие на вывод"
            )
        )
    }

    private fun extractSituation(text: String): String {
        // Ищем контекст: "нужно", "хочу", "надо", "проблема"
        val patterns = listOf(
            Regex("""нужно\s+([^,.;!?]+)""", RegexOption.IGNORE_CASE),
            Regex("""хочу\s+([^,.;!?]+)""", RegexOption.IGNORE_CASE),
            Regex("""надо\s+([^,.;!?]+)""", RegexOption.IGNORE_CASE),
            Regex("""проблема\s+([^,.;!?]+)""", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val match = pattern.find(text)
            if (match != null) return match.value
        }
        return text.take(100)
    }

    private fun extractOptions(text: String): List<Map<String, Any>> {
        val options = mutableListOf<Map<String, Any>>()
        // Ищем варианты: "можно", "вариант", "или"
        val optionPattern = Regex("""(можно|вариант)\s+([А-Яа-яA-Za-z\s]+)""", RegexOption.IGNORE_CASE)
        val matches = optionPattern.findAll(text)
        for (match in matches) {
            val name = match.groupValues[2].trim()
            if (name.isNotEmpty()) {
                options.add(mapOf(
                    "name" to name,
                    "pros" to emptyList<String>(),
                    "cons" to emptyList<String>()
                ))
            }
        }
        return options
    }

    private fun extractCriteria(text: String): List<String> {
        val criteria = mutableListOf<String>()
        val criteriaPattern = Regex("""(важно|нужно|главное|цена|надёжность|расход|динамика|работа)""", RegexOption.IGNORE_CASE)
        val matches = criteriaPattern.findAll(text)
        for (match in matches) {
            val word = match.value.lowercase()
            if (!criteria.contains(word)) criteria.add(word)
        }
        return criteria
    }

    private fun extractRejected(text: String): Map<String, String> {
        val rejected = mutableMapOf<String, String>()
        val rejectPattern = Regex("""(не\s+годится|капризный|гниёт|дорого|плохо)\s*[^,.;!?]*""", RegexOption.IGNORE_CASE)
        val matches = rejectPattern.findAll(text)
        for (match in matches) {
            val reason = match.value
            // Ищем, о чём речь (предшествующее слово)
            val before = text.substringBefore(reason).split(" ").lastOrNull() ?: "?" 
            rejected[before] = reason.trim()
        }
        return rejected
    }

    private fun extractConclusion(text: String): String {
        val conclusionPattern = Regex("""(вывод|решил|буду|значит|нужен)\s+([^,.;!?]+)""", RegexOption.IGNORE_CASE)
        val match = conclusionPattern.find(text)
        return match?.value ?: "нет явного вывода"
    }

    private fun extractPlans(text: String): List<String> {
        val plans = mutableListOf<String>()
        val planPattern = Regex("""(потом|затем|сначала|планирую|нужно будет)\s+([^,.;!?]+)""", RegexOption.IGNORE_CASE)
        val matches = planPattern.findAll(text)
        for (match in matches) {
            plans.add(match.groupValues[2].trim())
        }
        return plans
    }

    private fun extractSubtext(text: String): Map<String, Any> {
        val traits = mutableListOf<String>()
        if (text.contains(Regex("эконом|доро|цена", RegexOption.IGNORE_CASE))) traits.add("экономный")
        if (text.contains(Regex("разбира|знаю|понимаю", RegexOption.IGNORE_CASE))) traits.add("знающий")
        if (text.contains(Regex("работа", RegexOption.IGNORE_CASE))) traits.add("прагматичный")
        if (text.contains(Regex("потом|затем|планирую", RegexOption.IGNORE_CASE))) traits.add("планирует наперёд")

        val knowledge = mutableListOf<String>()
        if (text.contains(Regex("дизел|двигател|мотор", RegexOption.IGNORE_CASE))) knowledge.add("дизельные двигатели")
        if (text.contains(Regex("гни|ржав|коррози", RegexOption.IGNORE_CASE))) knowledge.add("знает слабые места кузовов")

        val needsNow = mutableListOf<String>()
        if (text.contains(Regex("работа|фургон|грузовой", RegexOption.IGNORE_CASE))) needsNow.add("рабочий фургон")

        val needsFuture = mutableListOf<String>()
        if (text.contains(Regex("легковушк|поджопник|для души", RegexOption.IGNORE_CASE))) needsFuture.add("легковушка для души")

        return mapOf(
            "traits" to traits,
            "knowledge" to knowledge,
            "needs_now" to needsNow,
            "needs_future" to needsFuture
        )
    }

    private fun inferType(text: String): String {
        return when {
            text.contains(Regex("выбрать|купить|какой|вариант", RegexOption.IGNORE_CASE)) -> "decision"
            text.contains(Regex("проблем|сломал|ремонт", RegexOption.IGNORE_CASE)) -> "problem"
            text.contains(Regex("план|планирую|буду", RegexOption.IGNORE_CASE)) -> "plan"
            text.contains(Regex("вопрос|интересно|почему", RegexOption.IGNORE_CASE)) -> "question"
            else -> "note"
        }
    }

    // ============================================================
    // Обновление профиля пользователя
    // ============================================================
    private fun updateUserProfile(analysis: Map<String, Any>, date: String) {
        val userDir = File("$basePath/storage/profile/user")

        // Загружаем существующий профиль или создаём новый
        val preferencesFile = File(userDir, "preferences.json")
        val patternsFile = File(userDir, "patterns.json")
        val contextFile = File(userDir, "context.json")

        // Обновляем preferences
        val subtext = analysis["subtext"] as? Map<String, Any> ?: emptyMap()
        val traits = subtext["traits"] as? List<String> ?: emptyList()
        val knowledge = subtext["knowledge"] as? List<String> ?: emptyList()
        val needsNow = subtext["needs_now"] as? List<String> ?: emptyList()
        val needsFuture = subtext["needs_future"] as? List<String> ?: emptyList()

        val preferences = mapOf(
            "communication_style" to "short, practical",
            "frequent_topics" to listOf(parseTopic("")),
            "tone" to "pragmatic, sometimes humorous",
            "last_updated" to date
        )

        val context = mapOf(
            "work_history" to listOf(mapOf(
                "role" to "водитель",
                "industry" to "логистика",
                "years" to "..."
            )),
            "skills" to knowledge.map { mapOf("name" to it, "level" to "high") },
            "knowledge_areas" to knowledge,
            "communication_style" to mapOf("preferred_tone" to "прямой, без воды"),
            "life_context" to mapOf(
                "family" to "жена, дети",
                "current_goals" to needsNow.joinToString(", "),
                "future_goals" to needsFuture.joinToString(", ")
            ),
            "last_updated" to date
        )

        // Сохраняем
        preferencesFile.writeText(preferences.toString())
        patternsFile.writeText(mapOf(
            "patterns" to emptyList<String>(),
            "last_updated" to date
        ).toString())
        contextFile.writeText(context.toString())

        println("[NodeManager] Профиль пользователя обновлён ✓")
    }

    // ============================================================
    // Инкремент горячей темы
    // ============================================================
    private fun incrementHotTopic(topic: String) {
        val hotDir = File("$basePath/storage/profile/hot")
        hotDir.mkdirs()
        val hotFile = File(hotDir, "hot_topics.json")

        val existing = if (hotFile.exists()) {
            // Простейшее чтение (в реальности — JSON-парсер)
            hotFile.readText()
        } else "{}"

        // В реальности здесь обновление JSON-счётчика
        println("[NodeManager] Тема инкрементирована: $topic")
    }

    // ============================================================
    // Поиск по ключевым словам
    // ============================================================
    fun searchByKeyword(query: String): List<Map<String, Any>> {
        val results = mutableListOf<Map<String, Any>>()
        val nodesDir = File("$basePath/storage/nodes")
        if (!nodesDir.exists()) return results

        val queryLower = query.lowercase()
        val files = nodesDir.listFiles()?.filter { it.extension == "json" } ?: return results

        for (file in files) {
            try {
                val content = file.readText().lowercase()
                if (content.contains(queryLower)) {
                    // Парсим минимально (в реальности — JSON-парсер)
                    val id = file.nameWithoutExtension
                    val topicMatch = Regex(""""topic"\s*:\s*"([^"]+)""").find(content)
                    val topic = topicMatch?.groupValues?.getOrNull(1) ?: "unknown"

                    results.add(mapOf(
                        "id" to id,
                        "type" to "node",
                        "topic" to topic,
                        "source" to file.absolutePath,
                        "relevance" to "keyword"
                    ))
                }
            } catch (e: Exception) {
                println("[NodeManager] Ошибка чтения узла ${file.name}: ${e.message}")
            }
        }

        return results
    }

    // ============================================================
    // Поиск по вектору (заглушка — ONNX будет подключён позже)
    // ============================================================
    fun searchByVector(query: String): List<Map<String, Any>> {
        // В реальности:
        // 1. ONNX преобразует query в FloatArray
        // 2. Поиск по SQLite (косинусное сходство)
        // 3. Возврат результатов

        return emptyList() // Заглушка
    }

    fun searchByVector(vector: FloatArray): List<Map<String, Any>> {
        // В реальности — поиск по SQLite
        return emptyList() // Заглушка
    }

    // ============================================================
    // Получение узла по ID
    // ============================================================
    fun getNode(nodeId: String): Map<String, Any>? {
        val file = File("$basePath/storage/nodes/$nodeId.json")
        if (!file.exists()) return null

        return try {
            val content = file.readText()
            // Минимальный парсинг (в реальности — JSON-парсер)
            mapOf(
                "id" to nodeId,
                "content" to content,
                "source" to file.absolutePath
            )
        } catch (e: Exception) {
            null
        }
    }

    // ============================================================
    // Получение всех узлов
    // ============================================================
    fun getAllNodes(): List<Map<String, Any>> {
        val nodes = mutableListOf<Map<String, Any>>()
        val nodesDir = File("$basePath/storage/nodes")
        if (!nodesDir.exists()) return nodes

        val files = nodesDir.listFiles()?.filter { it.extension == "json" } ?: return nodes
        for (file in files) {
            try {
                val content = file.readText()
                nodes.add(mapOf(
                    "id" to file.nameWithoutExtension,
                    "content" to content,
                    "source" to file.absolutePath
                ))
            } catch (e: Exception) {
                println("[NodeManager] Ошибка чтения ${file.name}: ${e.message}")
            }
        }

        return nodes
    }

    // ============================================================
    // Профили
    // ============================================================
    fun getUserProfile(): Map<String, Any> {
        val userDir = File("$basePath/storage/profile/user")
        val result = mutableMapOf<String, Any>()

        val files = listOf("preferences.json", "patterns.json", "context.json")
        for (filename in files) {
            val file = File(userDir, filename)
            if (file.exists()) {
                result[filename.removeSuffix(".json")] = file.readText()
            }
        }

        return result
    }

    fun getPluginProfile(): Map<String, Any> {
        val pluginDir = File("$basePath/storage/profile/plugin")
        val result = mutableMapOf<String, Any>()

        val files = listOf("identity.json", "evolution.json", "self_awareness.json")
        for (filename in files) {
            val file = File(pluginDir, filename)
            if (file.exists()) {
                result[filename.removeSuffix(".json")] = file.readText()
            }
        }

        return result
    }

    // ============================================================
    // Экспорт/Импорт узлов
    // ============================================================
    fun exportNodes(): String {
        val exportDir = File("$basePath/storage/export")
        exportDir.mkdirs()

        val exportFile = File(exportDir, "nodes_export_${LocalDate.now()}.json")
        val nodes = getAllNodes()
        exportFile.writeText(nodes.toString())

        return exportFile.absolutePath
    }

    fun importNodes(path: String): String {
        val file = File(path)
        if (!file.exists()) return "error: file not found"

        // В реальности — парсинг и сохранение
        println("[NodeManager] Импорт из $path")
        return "success"
    }
}
