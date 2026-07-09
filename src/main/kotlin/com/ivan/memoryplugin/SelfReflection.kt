package com.ivan.memoryplugin
/**
 * SelfReflection.kt — Саморефлексия плагина
 *
 * Анализирует логи работы плагина, выявляет паттерны,
 * обновляет профиль плагина (identity.json, evolution.json, self_awareness.json).
 *
 * Запускается раз в сутки из MemoryCore.
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */

import com.ivan.memoryplugin.NodeManager
import com.google.gson.GsonBuilder
import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate

/**
 * Анализирует работу плагина и обновляет его профиль.
 */
class SelfReflection(
    private val basePath: String,
    private val nodeManager: NodeManager
) {
    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("SelfReflection"))
    private val gson = GsonBuilder().setPrettyPrinting().create()

    // ============================================================
    // Главный метод — запуск саморефлексии
    // ============================================================
    fun runSelfReflection() {
        println("[SelfReflection] Запуск саморефлексии...")

        scope.launch(Dispatchers.Default) {
            try {
                val logAnalysis = analyzeLogs()
                val patternAnalysis = analyzePatterns()
                updatePluginProfile(logAnalysis, patternAnalysis)
                println("[SelfReflection] Саморефлексия завершена ✓")
            } catch (e: Exception) {
                println("[SelfReflection] Ошибка: ${e.message}")
            }
        }
    }

    // ============================================================
    // Анализ логов
    // ============================================================
    data class LogAnalysis(
        val logsAnalyzed: Int,
        val totalOperations: Int,
        val errors: Int,
        val successes: Int,
        val errorRate: Int,
        val mostCommonOperation: String,
        val analysisDate: String
    )

    private fun analyzeLogs(): LogAnalysis {
        val logsDir = File("$basePath/storage/logs")
        if (!logsDir.exists()) {
            return LogAnalysis(0, 0, 0, 0, 0, "none", LocalDate.now().toString())
        }

        val logFiles = logsDir.listFiles()
            ?.filter { it.extension == "log" || it.extension == "txt" }
            ?.sortedByDescending { it.lastModified() }
            ?: return LogAnalysis(0, 0, 0, 0, 0, "none", LocalDate.now().toString())

        val recentLogs = logFiles.take(3)

        var errorCount = 0
        var successCount = 0
        val operations = mutableListOf<String>()

        for (logFile in recentLogs) {
            try {
                val content = logFile.readText()
                val lines = content.lines()

                errorCount += lines.count { line ->
                    line.contains("ERROR", ignoreCase = true) ||
                    line.contains("Ошибка", ignoreCase = true)
                }
                successCount += lines.count { line ->
                    line.contains("success", ignoreCase = true) ||
                    line.contains("успеш", ignoreCase = true) ||
                    line.contains("✓", ignoreCase = true)
                }

                val ops = lines.filter { line ->
                    line.contains("save()", ignoreCase = true) ||
                    line.contains("search()", ignoreCase = true) ||
                    line.contains("createNode", ignoreCase = true)
                }
                operations.addAll(ops)
            } catch (e: Exception) {
                println("[SelfReflection] Ошибка чтения лога ${logFile.name}: ${e.message}")
            }
        }

        val totalOperations = operations.size
        val errorRate = if (totalOperations > 0) {
            (errorCount.toDouble() / totalOperations * 100).toInt()
        } else 0

        return LogAnalysis(
            logsAnalyzed = recentLogs.size,
            totalOperations = totalOperations,
            errors = errorCount,
            successes = successCount,
            errorRate = errorRate,
            mostCommonOperation = findMostCommonOperation(operations),
            analysisDate = LocalDate.now().toString()
        )
    }

    private fun findMostCommonOperation(operations: List<String>): String {
        var saveCount = 0
        var searchCount = 0
        var createCount = 0
        var otherCount = 0

        for (op in operations) {
            when {
                op.contains("save") -> saveCount++
                op.contains("search") -> searchCount++
                op.contains("createNode") -> createCount++
                else -> otherCount++
            }
        }

        return when {
            saveCount >= searchCount && saveCount >= createCount && saveCount >= otherCount -> "save"
            searchCount >= createCount && searchCount >= otherCount -> "search"
            createCount >= otherCount -> "createNode"
            else -> "other"
        }
    }

    // ============================================================
    // Анализ паттернов
    // ============================================================
    data class PatternAnalysis(
        val totalNodesAnalyzed: Int,
        val uniqueTopics: Int,
        val mostFrequentTopic: String,
        val patternsFound: List<String>,
        val analysisDate: String
    )

    private fun analyzePatterns(): PatternAnalysis {
        val nodes = nodeManager.getAllNodes()
        val topicCounts = mutableMapOf<String, Int>()

        for (node in nodes) {
            val content = node["content"] as? String ?: continue
            val match = Regex(""""topic"\s*:\s*"([^"]+)""").find(content)
            val topic = match?.groupValues?.getOrNull(1) ?: continue
            topicCounts[topic] = (topicCounts[topic] ?: 0) + 1
        }

        val patterns = mutableListOf<String>()
        var hasFrequent3 = false
        var hasFrequent5 = false

        for ((_, count) in topicCounts) {
            if (count >= 5) hasFrequent5 = true
            if (count >= 3) hasFrequent3 = true
        }

        if (hasFrequent3) {
            patterns.add("Пользователь часто возвращается к одним и тем же темам")
        }
        if (hasFrequent5) {
            patterns.add("Есть темы, требующие решения (частые упоминания)")
        }

        // Находим самую частую тему без maxByOrNull
        var mostFrequentTopic = "none"
        var maxCount = 0
        for ((topic, count) in topicCounts) {
            if (count > maxCount) {
                maxCount = count
                mostFrequentTopic = topic
            }
        }

        return PatternAnalysis(
            totalNodesAnalyzed = nodes.size,
            uniqueTopics = topicCounts.size,
            mostFrequentTopic = mostFrequentTopic,
            patternsFound = patterns,
            analysisDate = LocalDate.now().toString()
        )
    }

    // ============================================================
    // Обновление профиля плагина
    // ============================================================
    data class Identity(
        val purpose: String,
        val capabilities: List<String>,
        val limitations: List<String>,
        val lastUpdated: String
    )

    data class EvolutionEntry(
        val date: String,
        val changes: List<String>,
        val improvementsSuggested: List<String>
    )

    data class SelfAwareness(
        val strongAreas: List<String>,
        val weakAreas: List<String>,
        val blindSpots: List<String>,
        val growthAreas: List<String>,
        val lastUpdated: String
    )

    private fun updatePluginProfile(logAnalysis: LogAnalysis, patternAnalysis: PatternAnalysis) {
        val pluginDir = File("$basePath/storage/profile/plugin")
        pluginDir.mkdirs()

        // 1. identity.json
        val identityFile = File(pluginDir, "identity.json")
        val identity = Identity(
            purpose = "help user organize memory and find connections",
            capabilities = listOf(
                "node search",
                "vector search",
                "FIFO overflow",
                "self-reflection",
                "hot topic tracking",
                "user profiling"
            ),
            limitations = listOf(
                "doesn't know what happened before first launch",
                "no internet search (web_search_plugin — заглушка)",
                "no emotional understanding"
            ),
            lastUpdated = LocalDate.now().toString()
        )
        identityFile.writeText(gson.toJson(identity))
        println("[SelfReflection] identity.json обновлён ✓")

        // 2. evolution.json
        val evolutionFile = File(pluginDir, "evolution.json")
        val improvements = suggestImprovements(logAnalysis, patternAnalysis)

        val evolutionEntry = EvolutionEntry(
            date = LocalDate.now().toString(),
            changes = listOf(
                "Выполнена саморефлексия",
                "Проанализировано ${logAnalysis.totalOperations} операций",
                "Ошибок: ${logAnalysis.errors}",
                "Паттернов найдено: ${patternAnalysis.patternsFound.size}"
            ),
            improvementsSuggested = improvements
        )

        val existingEvolution = if (evolutionFile.exists()) {
            try {
                evolutionFile.readText()
            } catch (e: Exception) {
                "[]"
            }
        } else "[]"

        val newEvolution: String = if (existingEvolution.trim() == "[]" || existingEvolution.trim().isEmpty()) {
            gson.toJson(listOf(evolutionEntry))
        } else {
            val trimmed = existingEvolution.trimEnd(']').trimEnd(',')
            "$trimmed,${gson.toJson(evolutionEntry)}]"
        }
        evolutionFile.writeText(newEvolution)
        println("[SelfReflection] evolution.json обновлён ✓")

        // 3. self_awareness.json
        val awarenessFile = File(pluginDir, "self_awareness.json")
        val errorRate = logAnalysis.errorRate

        val weakAreas = when {
            errorRate > 20 -> listOf("high error rate ($errorRate%)")
            errorRate > 10 -> listOf("moderate error rate ($errorRate%)")
            else -> listOf("error rate is acceptable ($errorRate%)")
        }

        val awareness = SelfAwareness(
            strongAreas = listOf(
                "node creation and search",
                "FIFO overflow handling",
                "daily text saving"
            ),
            weakAreas = weakAreas,
            blindSpots = listOf(
                "doesn't notice jokes or sarcasm",
                "no emotional understanding",
                "no internet search capability"
            ),
            growthAreas = listOf(
                "improve vector search accuracy",
                "add emotional understanding",
                "connect web_search_plugin for internet queries"
            ),
            lastUpdated = LocalDate.now().toString()
        )
        awarenessFile.writeText(gson.toJson(awareness))
        println("[SelfReflection] self_awareness.json обновлён ✓")
    }

    // ============================================================
    // Предложения по улучшению
    // ============================================================
    private fun suggestImprovements(logAnalysis: LogAnalysis, patternAnalysis: PatternAnalysis): List<String> {
        val suggestions = mutableListOf<String>()

        if (logAnalysis.errorRate > 20) {
            suggestions.add("Снизить количество ошибок (текущий уровень: ${logAnalysis.errorRate}%)")
        }

        if (patternAnalysis.patternsFound.isNotEmpty()) {
            suggestions.add("Обработать повторяющиеся темы пользователя")
        }

        suggestions.add("Улучшить векторный поиск (ONNX)")
        suggestions.add("Подключить web_search_plugin для поиска в интернете")

        return suggestions
    }

    // ============================================================
    // Ручной запуск (из API)
    // ============================================================
    fun forceReflection(): String {
        println("[SelfReflection] Принудительный запуск...")
        runSelfReflection()
        return "success"
    }

    // ============================================================
    // Получение текущего профиля плагина
    // ============================================================
    fun getPluginIdentity(): String {
        val identityFile = File("$basePath/storage/profile/plugin/identity.json")
        if (!identityFile.exists()) return "{}"
        return try {
            identityFile.readText()
        } catch (e: Exception) {
            "{}"
        }
    }

    fun getPluginEvolution(): String {
        val evolutionFile = File("$basePath/storage/profile/plugin/evolution.json")
        if (!evolutionFile.exists()) return "[]"
        return try {
            evolutionFile.readText()
        } catch (e: Exception) {
            "[]"
        }
    }

    fun getPluginAwareness(): String {
        val awarenessFile = File("$basePath/storage/profile/plugin/self_awareness.json")
        if (!awarenessFile.exists()) return "{}"
        return try {
            awarenessFile.readText()
        } catch (e: Exception) {
            "{}"
        }
    }
}
