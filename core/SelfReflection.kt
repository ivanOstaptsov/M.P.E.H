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

package com.wolflauncher.memoryplugin.core

import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/**
 * Анализирует работу плагина и обновляет его профиль.
 */
class SelfReflection(
    private val basePath: String,
    private val nodeManager: NodeManager
) {
    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("SelfReflection"))

    // ============================================================
    // Главный метод — запуск саморефлексии
    // ============================================================
    fun runSelfReflection() {
        println("[SelfReflection] Запуск саморефлексии...")

        scope.launch(Dispatchers.Default) {
            try {
                // 1. Анализируем логи
                val logAnalysis = analyzeLogs()

                // 2. Анализируем паттерны
                val patternAnalysis = analyzePatterns()

                // 3. Обновляем профиль плагина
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
    private fun analyzeLogs(): Map<String, Any> {
        val logsDir = File("$basePath/storage/logs")
        if (!logsDir.exists()) return mapOf("error" to "logs directory not found")

        val logFiles = logsDir.listFiles()
            ?.filter { it.extension == "log" || it.extension == "txt" }
            ?.sortedByDescending { it.lastModified() }
            ?: return mapOf("error" to "no log files")

        // Берём последние 3 лога
        val recentLogs = logFiles.take(3)

        var errorCount = 0
        var successCount = 0
        val operations = mutableListOf<String>()

        for (logFile in recentLogs) {
            try {
                val content = logFile.readText()
                val lines = content.lines()

                // Считаем ошибки и успехи
                errorCount += lines.count { it.contains("ERROR", ignoreCase = true) || it.contains("Ошибка", ignoreCase = true) }
                successCount += lines.count { it.contains("success", ignoreCase = true) || it.contains("успеш", ignoreCase = true) || it.contains("✓", ignoreCase = true) }

                // Извлекаем операции
                val ops = lines.filter { it.contains("save()", ignoreCase = true) || it.contains("search()", ignoreCase = true) || it.contains("createNode", ignoreCase = true) }
                operations.addAll(ops)
            } catch (e: Exception) {
                println("[SelfReflection] Ошибка чтения лога ${logFile.name}: ${e.message}")
            }
        }

        val totalOperations = operations.size
        val errorRate = if (totalOperations > 0) {
            (errorCount.toDouble() / totalOperations * 100).toInt()
        } else 0

        return mapOf(
            "logs_analyzed" to recentLogs.size,
            "total_operations" to totalOperations,
            "errors" to errorCount,
            "successes" to successCount,
            "error_rate" to errorRate,
            "most_common_operation" to findMostCommonOperation(operations),
            "analysis_date" to LocalDate.now().toString()
        )
    }

    private fun findMostCommonOperation(operations: List<String>): String {
        val counts = mutableMapOf<String, Int>()
        for (op in operations) {
            val key = when {
                op.contains("save") -> "save"
                op.contains("search") -> "search"
                op.contains("createNode") -> "createNode"
                else -> "other"
            }
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts.maxByOrNull { it.value }?.key ?: "unknown"
    }

    // ============================================================
    // Анализ паттернов
    // ============================================================
    private fun analyzePatterns(): Map<String, Any> {
        // Анализируем узлы для выявления повторяющихся тем
        val nodes = nodeManager.getAllNodes()
        val topicCounts = mutableMapOf<String, Int>()

        for (node in nodes) {
            val content = node["content"] as? String ?: continue
            // Извлекаем topic
            val match = Regex(""""topic"\s*:\s*"([^"]+)""").find(content)
            val topic = match?.groupValues?.getOrNull(1) ?: continue
            topicCounts[topic] = (topicCounts[topic] ?: 0) + 1
        }

        // Выявляем повторяющиеся паттерны
        val patterns = mutableListOf<String>()
        if (topicCounts.any { it.value >= 3 }) {
            patterns.add("Пользователь часто возвращается к одним и тем же темам")
        }
        if (topicCounts.any { it.value >= 5 }) {
            patterns.add("Есть темы, требующие решения (частые упоминания)")
        }

        return mapOf(
            "total_nodes_analyzed" to nodes.size,
            "unique_topics" to topicCounts.size,
            "most_frequent_topic" to topicCounts.maxByOrNull { it.value }?.key ?: "none",
            "patterns_found" to patterns,
            "analysis_date" to LocalDate.now().toString()
        )
    }

    // ============================================================
    // Обновление профиля плагина
    // ============================================================
    private fun updatePluginProfile(logAnalysis: Map<String, Any>, patternAnalysis: Map<String, Any>) {
        val pluginDir = File("$basePath/storage/profile/plugin")
        pluginDir.mkdirs()

        // 1. identity.json — кто я, что умею
        val identityFile = File(pluginDir, "identity.json")
        val identity = mapOf(
            "purpose" to "help user organize memory and find connections",
            "capabilities" to listOf(
                "node search",
                "vector search",
                "FIFO overflow",
                "self-reflection",
                "hot topic tracking",
                "user profiling"
            ),
            "limitations" to listOf(
                "doesn't know what happened before first launch",
                "no internet search (web_search_plugin — заглушка)",
                "no emotional understanding"
            ),
            "last_updated" to LocalDate.now().toString()
        )
        identityFile.writeText(identity.toString())
        println("[SelfReflection] identity.json обновлён ✓")

        // 2. evolution.json — как менялся плагин
        val evolutionFile = File(pluginDir, "evolution.json")
        val evolutionEntry = mapOf(
            "date" to LocalDate.now().toString(),
            "changes" to listOf(
                "Выполнена саморефлексия",
                "Проанализировано ${logAnalysis["total_operations"]} операций",
                "Ошибок: ${logAnalysis["errors"]}",
                "Паттернов найдено: ${(patternAnalysis["patterns_found"] as? List<String>)?.size ?: 0}"
            ),
            "improvements_suggested" to suggestImprovements(logAnalysis, patternAnalysis)
        )

        // Добавляем запись в историю эволюции
        val existingEvolution = if (evolutionFile.exists()) {
            try {
                evolutionFile.readText()
            } catch (e: Exception) {
                "[]"
            }
        } else "[]"

        // В реальности — JSON-массив. Сейчас просто дописываем.
        val newEvolution = if (existingEvolution == "[]") {
            "[${evolutionEntry}]"
        } else {
            // Упрощённо: удаляем закрывающую скобку и добавляем новую запись
            existingEvolution.trimEnd(']') + ",${evolutionEntry}]"
        }
        evolutionFile.writeText(newEvolution)
        println("[SelfReflection] evolution.json обновлён ✓")

        // 3. self_awareness.json — сильные/слабые стороны
        val awarenessFile = File(pluginDir, "self_awareness.json")
        val errorRate = logAnalysis["error_rate"] as? Int ?: 0
        val awareness = mapOf(
            "strong_areas" to listOf(
                "node creation and search",
                "FIFO overflow handling",
                "daily text saving"
            ),
            "weak_areas" to when {
                errorRate > 20 -> listOf("high error rate ($errorRate%)")
                errorRate > 10 -> listOf("moderate error rate ($errorRate%)")
                else -> listOf("error rate is acceptable ($errorRate%)")
            },
            "blind_spots" to listOf(
                "doesn't notice jokes or sarcasm",
                "no emotional understanding",
                "no internet search capability"
            ),
            "growth_areas" to listOf(
                "improve vector search accuracy",
                "add emotional understanding",
                "connect web_search_plugin for internet queries"
            ),
            "last_updated" to LocalDate.now().toString()
        )
        awarenessFile.writeText(awareness.toString())
        println("[SelfReflection] self_awareness.json обновлён ✓")
    }

    // ============================================================
    // Предложения по улучшению
    // ============================================================
    private fun suggestImprovements(logAnalysis: Map<String, Any>, patternAnalysis: Map<String, Any>): List<String> {
        val suggestions = mutableListOf<String>()

        val errorRate = logAnalysis["error_rate"] as? Int ?: 0
        if (errorRate > 20) {
            suggestions.add("Снизить количество ошибок (текущий уровень: $errorRate%)")
        }

        val patterns = patternAnalysis["patterns_found"] as? List<String> ?: emptyList()
        if (patterns.isNotEmpty()) {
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
    fun getPluginIdentity(): Map<String, Any> {
        val identityFile = File("$basePath/storage/profile/plugin/identity.json")
        if (!identityFile.exists()) return emptyMap()

        return try {
            val content = identityFile.readText()
            mapOf("identity" to content)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun getPluginEvolution(): Map<String, Any> {
        val evolutionFile = File("$basePath/storage/profile/plugin/evolution.json")
        if (!evolutionFile.exists()) return emptyMap()

        return try {
            val content = evolutionFile.readText()
            mapOf("evolution" to content)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun getPluginAwareness(): Map<String, Any> {
        val awarenessFile = File("$basePath/storage/profile/plugin/self_awareness.json")
        if (!awarenessFile.exists()) return emptyMap()

        return try {
            val content = awarenessFile.readText()
            mapOf("self_awareness" to content)
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
