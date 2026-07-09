package com.ivan.memoryplugin

import com.wolflauncher.memoryplugin.core.EmbeddingModel
import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeoutException

class MemoryCore(
    private val basePath: String = "/home/data/plugins/MemoryPlugin"
) {
    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("MemoryCore"))

    lateinit var nodeManager: NodeManager
    lateinit var layerManager: LayerManager
    lateinit var hotTracker: HotTracker
    lateinit var selfReflection: SelfReflection
    lateinit var embeddingModel: EmbeddingModel
    lateinit var vectorDb: VectorDatabase

    var isInitialized: Boolean = false
        private set

    fun init() {
        println("[MemoryCore] Инициализация...")
        createDirectories()

        // Инициализируем базу данных
        vectorDb = VectorDatabase("$basePath/storage/vectors.db")
        vectorDb.init()

        // Инициализируем модель
        embeddingModel = EmbeddingModel(
    "$basePath/src/main/resources/model-quant.onnx",
    "$basePath/src/main/resources/vocab.txt"
)

        // Инициализируем менеджеры
        nodeManager = NodeManager(basePath, vectorDb, embeddingModel)
        layerManager = LayerManager(basePath)
        hotTracker = HotTracker(basePath)
        selfReflection = SelfReflection(basePath, nodeManager)

        isInitialized = true
        println("[MemoryCore] Инициализация завершена ✓")
        startBackgroundJobs()
    }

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
        dirs.forEach { File(it).mkdirs() }
        println("[MemoryCore] Директории созданы ✓")
    }

    fun save(text: String, metadata: Map<String, String> = emptyMap()): String {
        if (!isInitialized) return "error: not initialized"
        println("[MemoryCore] save() — сохраняю текст...")

        val today = LocalDate.now().toString()
        val dailyFile = File("$basePath/storage/daily/$today.md")

        scope.launch(Dispatchers.IO) {
            dailyFile.appendText(
                "\n---\n## ${LocalTime.now()}\n$text\n${if (metadata.isNotEmpty()) "metadata: $metadata\n" else ""}"
            )
            println("[MemoryCore] Текст сохранён в daily/$today.md")
        }

        scope.launch(Dispatchers.Default) {
            nodeManager.createNode(text, today, metadata)
        }

        return "success"
    }

    fun search(query: String): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        println("[MemoryCore] search() — ищу: $query")

        val results = mutableListOf<Map<String, Any>>()

        // 1. Векторный поиск
        try {
            val vector = embeddingModel.encode(query)
            val dbResults = vectorDb.searchByVector(vector)
            dbResults.forEach { results.add(it) }
        } catch (e: Exception) {
            println("[MemoryCore] Ошибка векторного поиска: ${e.message}")
        }

        // 2. Поиск по ключевым словам
        val deferredResults = scope.async(Dispatchers.Default) {
            val nodeResults = nodeManager.searchByKeyword(query)
            val weeklyResults = searchWeekly(query)

            val combined = mutableMapOf<String, Map<String, Any>>()
            nodeResults.forEach { combined[it["id"] as String] = it }
            weeklyResults.forEach { combined[it["id"] as String] = it }
            combined.values.toList()
        }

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

    private fun searchWeekly(query: String): List<Map<String, Any>> {
        val results = mutableListOf<Map<String, Any>>()
        val weeklyDir = File("$basePath/storage/weekly")
        if (!weeklyDir.exists()) return results

        val files = weeklyDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return results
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

    fun searchByVector(vector: FloatArray): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        return vectorDb.searchByVector(vector)
    }

    fun searchByNode(nodeId: String): Map<String, Any>? {
        if (!isInitialized) return null
        return nodeManager.getNode(nodeId)
    }

    fun getHotTopics(): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        return hotTracker.getHotTopics()
    }

    fun getAllNodes(): List<Map<String, Any>> {
        if (!isInitialized) return emptyList()
        return nodeManager.getAllNodes()
    }

    fun getUserProfile(): Map<String, Any> {
        if (!isInitialized) return emptyMap()
        return nodeManager.getUserProfile()
    }

    fun getPluginProfile(): Map<String, Any> {
        if (!isInitialized) return emptyMap()
        return nodeManager.getPluginProfile()
    }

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

        exportFile.writeText(data.toString())
        println("[MemoryCore] Экспорт завершён: ${exportFile.absolutePath}")
        return exportFile.absolutePath
    }

    private fun startBackgroundJobs() {
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                try {
                    layerManager.checkRollover()
                } catch (e: Exception) {
                    println("[MemoryCore] Ошибка rollover: ${e.message}")
                }
                delay(30 * 60 * 1000L)
            }
        }

        scope.launch(Dispatchers.Default) {
            while (isActive) {
                try {
                    hotTracker.checkHotTopics(nodeManager)
                } catch (e: Exception) {
                    println("[MemoryCore] Ошибка hot check: ${e.message}")
                }
                delay(6 * 60 * 60 * 1000L)
            }
        }

        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(24 * 60 * 60 * 1000L)
                try {
                    selfReflection.runSelfReflection()
                } catch (e: Exception) {
                    println("[MemoryCore] Ошибка саморефлексии: ${e.message}")
                }
            }
        }

        println("[MemoryCore] Фоновые задачи запущены ✓")
    }

    fun shutdown() {
        println("[MemoryCore] Завершение работы...")
        scope.cancel()
        vectorDb.close()
        println("[MemoryCore] Завершено ✓")
    }
}
