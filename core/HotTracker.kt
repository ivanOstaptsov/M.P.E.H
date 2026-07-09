/**
 * HotTracker.kt — Отслеживание горячих тем
 *
 * Следит за частотой упоминаний тем.
 * Порог: 5 раз за неделю → тема становится «горячей».
 * Если активна более 2 недель → плагин предлагает решение.
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */

package com.wolflauncher.memoryplugin.core

import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Отслеживает горячие темы и управляет их статусом.
 */
class HotTracker(private val basePath: String) {

    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("HotTracker"))

    // ============================================================
    // Константы
    // ============================================================
    companion object {
        const val HOT_THRESHOLD = 5       // 5 упоминаний за неделю → горячая
        const val PROMPT_THRESHOLD = 14   // 14 дней активна → предложить решение
        const val DECAY_DAYS = 30         // 30 дней без упоминаний → остывает
    }

    // ============================================================
    // Проверка горячих тем (вызывается по таймеру)
    // ============================================================
    fun checkHotTopics(nodeManager: NodeManager) {
        println("[HotTracker] Проверка горячих тем...")

        val hotFile = File("$basePath/storage/profile/hot/hot_topics.json")
        if (!hotFile.exists()) {
            println("[HotTracker] Файл hot_topics.json не найден. Создаю...")
            hotFile.parentFile.mkdirs()
            hotFile.writeText("{}")
            return
        }

        // В реальности здесь:
        // 1. Читаются все узлы за последние 7 дней
        // 2. Группируются по темам
        // 3. Считается частота каждой темы
        // 4. Если частота >= 5 → помечается как горячая
        // 5. Если активна > 14 дней → формируется предложение

        val nodes = nodeManager.getAllNodes()
        val topicCounts = mutableMapOf<String, Int>()

        for (node in nodes) {
            val content = node["content"] as? String ?: continue
            val topic = parseTopicFromContent(content)
            if (topic.isNotEmpty()) {
                topicCounts[topic] = (topicCounts[topic] ?: 0) + 1
            }
        }

        // Формируем обновлённый список горячих тем
        val hotTopics = mutableMapOf<String, Map<String, Any>>()

        for ((topic, count) in topicCounts) {
            if (count >= HOT_THRESHOLD) {
                hotTopics[topic] = mapOf(
                    "topic" to topic,
                    "frequency" to count,
                    "status" to "🔥 HOT",
                    "active_since" to LocalDate.now().toString(),
                    "days_active" to 1,
                    "suggested_action" to if (count >= PROMPT_THRESHOLD) {
                        "Предложить пользователю решение"
                    } else {
                        "Наблюдение"
                    }
                )
                println("[HotTracker] 🔥 Горячая тема: $topic (${count} раз)")
            }
        }

        // Сохраняем
        scope.launch(Dispatchers.IO) {
            hotFile.writeText(hotTopics.toString())
            println("[HotTracker] Горячие темы сохранены ✓")
        }
    }

    private fun parseTopicFromContent(content: String): String {
        // Простейший парсинг темы из JSON-содержимого узла
        val match = Regex(""""topic"\s*:\s*"([^"]+)""").find(content)
        return match?.groupValues?.getOrNull(1) ?: ""
    }

    // ============================================================
    // Получение списка горячих тем
    // ============================================================
    fun getHotTopics(): List<Map<String, Any>> {
        val hotFile = File("$basePath/storage/profile/hot/hot_topics.json")
        if (!hotFile.exists()) return emptyList()

        try {
            val content = hotFile.readText()
            // В реальности — JSON-парсер
            // Сейчас возвращаем заглушку

            // Пробуем извлечь хотя бы темы
            val topics = mutableListOf<Map<String, Any>>()
            val topicMatches = Regex(""""topic"\s*:\s*"([^"]+)""").findAll(content)
            for (match in topicMatches) {
                topics.add(mapOf(
                    "topic" to match.groupValues[1],
                    "status" to "🔥 HOT"
                ))
            }

            return topics
        } catch (e: Exception) {
            println("[HotTracker] Ошибка чтения hot_topics.json: ${e.message}")
            return emptyList()
        }
    }

    // ============================================================
    // Инкремент темы (вызывается при сохранении)
    // ============================================================
    fun incrementTopic(topic: String) {
        scope.launch(Dispatchers.IO) {
            val hotFile = File("$basePath/storage/profile/hot/hot_topics.json")
            val existing = if (hotFile.exists()) {
                hotFile.readText()
            } else "{}"

            // В реальности — обновление JSON
            println("[HotTracker] Тема инкрементирована: $topic")
        }
    }

    // ============================================================
    // Получение статистики по горячим темам
    // ============================================================
    fun getHotStats(): Map<String, Any> {
        val hotTopics = getHotTopics()
        return mapOf(
            "total_hot_topics" to hotTopics.size,
            "threshold" to HOT_THRESHOLD,
            "prompt_after_days" to PROMPT_THRESHOLD,
            "decay_days" to DECAY_DAYS
        )
    }

    // ============================================================
    // Ручное управление
    // ============================================================

    /**
     * Сбрасывает все горячие темы.
     */
    fun resetHotTopics(): String {
        val hotFile = File("$basePath/storage/profile/hot/hot_topics.json")
        hotFile.writeText("{}")
        println("[HotTracker] Горячие темы сброшены")
        return "success"
    }

    /**
     * Устанавливает произвольный порог горячести.
     */
    fun setThreshold(threshold: Int): String {
        if (threshold < 1) return "error: threshold must be >= 1"
        // В реальности — сохранение в конфиг
        println("[HotTracker] Порог изменён на $threshold")
        return "success"
    }
}
