/**
 * MemoryCore.kt — Главный оркестратор плагина памяти
 *
 * Запускает все модули, фоновые задачи, управляет жизненным циклом.
 * Точка входа: save(), search()
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */

package com.wolflauncher.memoryplugin.core

import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/**
 * Главный класс плагина памяти.
 * Инициализирует все модули и запускает фоновые задачи.
 */
class MemoryCore(
    private val basePath: String = "/home/data/plugins/MemoryPlugin"
) {
    // ============================================================
    // Пул корутин — SupervisorJob (ошибка в одном не валит другие)
    // ============================================================
    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("MemoryCore"))

    // ============================================================
    // Модули
    // ============================================================
    lateinit var nodeManager: NodeManager
    lateinit var layerManager: LayerManager
    lateinit var hotTracker: HotTracker
    lateinit var selfReflection: SelfReflection

    // ============================================================
    // Статус
    // ============================================================
    var isInitialized: Boolean = false
        private set

    // ============================================================
    // Инициализация
    // ============================================================
    fun init() {
        println("[MemoryCore] Инициализация...")

        // Создаём структуру директорий
        createDirectories()

        // Инициализируем модули
        nodeManager = NodeManager(basePath)
        layerManager = LayerManager(basePath)
        hotTracker = HotTracker(basePath)
        selfReflection = SelfReflection(basePath, nodeManager)

        isInitialized = true
        println("[MemoryCore] Инициализация завершена ✓")

        // Запускаем фоновые задачи
        startBackgroundJobs()
    }

    // ============================================================
    // Создание директорий
    // ============================================================
    private fun createDirectories() {
        val dirs = listOf(
            "$basePath/storage/daily",
            "$basePath/storage/weekly",
            "$basePath/storage/quarters",
            "$basePath/storage/archive",
            "$basePath/storage/nodes",
            "$basePath/storage/vectors",
            "$basePath/storage/profile/user",
            "$basePath/storage/profile/plugin",
            "$basePath/storage/profile/hot",
            "$basePath/storage/logs",
            "$basePath/core",
            "$basePath/plugins",
            "$basePath/config"
        )
        dirs.forEach { path ->
            File(path).mkdirs()
        }
        println("[MemoryCore] Директории созданы ✓")
    }

    // ============================================================
    // API: save() — сохраняет текст в память
    // ============================================================
    fun save(text: String, metadata: Map<String, String> = emptyMap()): String {
        if (!isInitialized) return "error: not initialized"
        println("[MemoryCore] save() — сохраняю текст...")

        val today = LocalDate.now().toString() // 2026-07-20
        val dailyFile = File("$basePath/storage/daily/$today.md")

        // 1. Сохраняем сырой текст (в корутине IO)
        scope.launch(Dispatchers.IO) {
            dailyFile.appendText(
                "\n---\n## ${LocalTime.now()}\n$text\n${if (metadata.isNotEmpty()) "metadata: $metadata\n" else ""}"
            )
            println("[MemoryCore] Текст сохранён в daily/$today.md")
        }

        // 2. Создаём узел (в корутине Default — LLM-анализ)
        scope.launch(Dispatchers.Default) {
            nodeManager.createNode(text, today, metadata)
        }

        return "success"
    }

    // ============================================================
    // API: saveFile() — сохраняет содержимое файла
    // ============================================================
    fun saveFile(path: String): String {
        val file = File(path)
        if (!file.exists()) return "error: file not found"
        val text = file.readText()
        return save(text, mapOf("source" to path))
    }

    // ============================================================
    // API: search() — поиск по смыслу, ключевым словам и узлам
    // ============================================================
    fun search(query: String): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        println("[MemoryCore] search() — ищу: $query")

        val results = mutableListOf<Map<String, Any>>()

        // Параллельный поиск по всем источникам
        val deferredResults = scope.async(Dispatchers.Default) {
            val nodeResults = nodeManager.searchByKeyword(query)
            val vectorResults = nodeManager.searchByVector(query)
            val weeklyResults = searchWeekly(query)

            // Объединяем, убираем дубликаты
            val combined = mutableMapOf<String, Map<String, Any>>()
            nodeResults.forEach { combined[it["id"] as String] = it }
            vectorResults.forEach { combined[it["id"] as String] = it }
            weeklyResults.forEach { combined[it["id"] as String] = it }

            combined.values.toList()
        }

        // Ждём результаты с таймаутом
        runBlocking {
            try {
                withTimeout(5000) {
                    results.addAll(deferredResults.await())
                }
            } catch (e: TimeoutException) {
                println("[MemoryCore] Поиск превысил таймаут")
            }
        }

        println("[MemoryCore] Найдено результатов: ${results.size}")
        return results
    }

    // ============================================================
    // Внутренний поиск по weekly (текущая рабочая неделя — сырая)
    // ============================================================
    private fun searchWeekly(query: String): List<Map<String, Any>> {
        val results = mutableListOf<Map<String, Any>>()
        val weeklyDir = File("$basePath/storage/weekly")
        if (!weeklyDir.exists()) return results

        val files = weeklyDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return results
        // Текущая неделя — первая (самая свежая)
        val currentWeek = files.firstOrNull() ?: return results

        if (currentWeek.name.startsWith("week_") && currentWeek.extension == "md") {
            val content = currentWeek.readText()
            if (content.contains(query, ignoreCase = true)) {
                results.add(mapOf(
                    "id" to currentWeek.nameWithoutExtension,
                    "type" to "weekly_raw",
                    "source" to currentWeek.absolutePath,
                    "snippet" to content.take(500)
                ))
            }
        }

        return results
    }

    // ============================================================
    // API: searchByDate()
    // ============================================================
    fun searchByDate(date: String): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        val file = File("$basePath/storage/daily/$date.md")
        if (!file.exists()) return emptyList()

        return listOf(mapOf(
            "id" to date,
            "type" to "daily",
            "source" to file.absolutePath,
            "content" to file.readText()
        ))
    }

    // ============================================================
    // API: searchByVector()
    // ============================================================
    fun searchByVector(vector: FloatArray): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        return nodeManager.searchByVector(vector)
    }

    // ============================================================
    // API: searchByNode()
    // ============================================================
    fun searchByNode(nodeId: String): Map<String, Any>? {
        if (!isInitialized) return null
        return nodeManager.getNode(nodeId)
    }

    // ============================================================
    // API: getHotTopics()
    // ============================================================
    fun getHotTopics(): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        return hotTracker.getHotTopics()
    }

    // ============================================================
    // API: getAllNodes()
    // ============================================================
    fun getAllNodes(): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        return nodeManager.getAllNodes()
    }

    // ============================================================
    // API: getUserProfile()
    // ============================================================
    fun getUserProfile(): Map<String, Any> {
        if (!isInitialized) return emptyMap()
        return nodeManager.getUserProfile()
    }

    // ============================================================
    // API: getPluginProfile()
    // ============================================================
    fun getPluginProfile(): Map<String, Any> {
        if (!isInitialized) return emptyMap()
        return nodeManager.getPluginProfile()
    }

    // ============================================================
    // API: getMemoryStats()
    // ============================================================
    fun getMemoryStats(): Map<String, Any> {
        if (!isInitialized) return emptyMap()

        val dailyCount = File("$basePath/storage/daily").listFiles()?.size ?: 0
        val weeklyCount = File("$basePath/storage/weekly").listFiles()?.size ?: 0
        val quartersCount = File("$basePath/storage/quarters").listFiles()?.size ?: 0
        val archiveMonths = File("$basePath/storage/archive").listFiles()
            ?.filter { it.isDirectory }?.size ?: 0
        val nodesCount = nodeManager.getAllNodes().size
        val hotCount = hotTracker.getHotTopics().size

        return mapOf(
            "total_nodes" to nodesCount,
            "daily_files" to dailyCount,
            "weekly_files" to weeklyCount,
            "quarters_files" to quartersCount,
            "archive_months" to archiveMonths,
            "hot_topics" to hotCount,
            "last_updated" to LocalDate.now().toString()
        )
    }

    // ============================================================
    // API: exportMemory()
    // ============================================================
    fun exportMemory(): String {
        if (!isInitialized) return "error: not initialized"

        val exportPath = "$basePath/storage/export"
        File(exportPath).mkdirs()

        val timestamp = LocalDate.now().toString()
        val exportFile = File("$exportPath/memory_export_$timestamp.json")

        val data = mapOf(
            "export_date" to timestamp,
            "stats" to getMemoryStats(),
            "nodes" to nodeManager.getAllNodes(),
            "profile_user" to nodeManager.getUserProfile(),
            "profile_plugin" to nodeManager.getPluginProfile(),
            "hot_topics" to hotTracker.getHotTopics()
        )

        // Простейшая сериализация (в реальности использовать Gson/Kotlinx)
        exportFile.writeText(data.toString())
        println("[MemoryCore] Экспорт завершён: ${exportFile.absolutePath}")

        return exportFile.absolutePath
    }

    // ============================================================
    // Фоновые задачи
    // ============================================================
    private fun startBackgroundJobs() {
        // 1. Rollover — проверка каждые 30 минут (упрощённо)
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                try {
                    layerManager.checkRollover()
                } catch (e: Exception) {
                    println("[MemoryCore] Ошибка rollover: ${e.message}")
                }
                delay(30 * 60 * 1000L) // 30 минут
            }
        }

        // 2. Hot Check — каждые 6 часов
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                try {
                    hotTracker.checkHotTopics(nodeManager)
                } catch (e: Exception) {
                    println("[MemoryCore] Ошибка hot check: ${e.message}")
                }
                delay(6 * 60 * 60 * 1000L) // 6 часов
            }
        }

        // 3. Саморефлексия — раз в сутки
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(24 * 60 * 60 * 1000L) // 24 часа
                try {
                    selfReflection.runSelfReflection()
                } catch (e: Exception) {
                    println("[MemoryCore] Ошибка саморефлексии: ${e.message}")
                }
            }
        }

        println("[MemoryCore] Фоновые задачи запущены ✓")
    }

    // ============================================================
    // Остановка
    // ============================================================
    fun shutdown() {
        println("[MemoryCore] Завершение работы...")
        scope.cancel()
        println("[MemoryCore] Завершено ✓")
    }
}
