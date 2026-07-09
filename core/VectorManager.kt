/**
 * VectorManager.kt — Векторный поиск с приоритетной очередью
 *
 * FIFO-слои: daily(1) → currentWeek(2) → olderWeekly(3) → quarters(4) → archive(5)
 * Поиск: сначала быстрый ответ из top-слоёв, потом фоновый докоп до архива
 * Если >0.9 сходства в архиве → «А, я вспомнил!»
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */

package com.ivan.memoryplugin

import com.google.gson.GsonBuilder
import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import kotlin.math.sqrt

// ============================================================
// Data-классы
// ============================================================
data class VectorRecord(
    val id: String,
    val nodeId: String,
    val layer: String,
    val vector: FloatArray,
    val textPreview: String,
    val timestamp: String,
    val priority: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VectorRecord) return false
        return id == other.id
    }
    override fun hashCode(): Int = id.hashCode()
}

data class QueueStatus(
    val currentLayer: String = "idle",
    val pending: Int = 0,
    val completed: Int = 0,
    val layersRemaining: List<String> = emptyList()
)

data class SearchResult(
    val text: String,
    val layer: String,
    val score: Float,
    val isFlashback: Boolean = false
)

// ============================================================
// VectorManager
// ============================================================
class VectorManager(
    private val basePath: String,
    private val nodeManager: NodeManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val vectorsInRam = mutableListOf<VectorRecord>()
    private val vectorQueue = mutableListOf<VectorTask>()

    @Volatile private var currentLayer: String = "idle"
    @Volatile private var pendingCount: Int = 0
    @Volatile private var completedCount: Int = 0

    private data class VectorTask(
        val nodeId: String,
        val text: String,
        val layer: String,
        val priority: Int,
        val timestamp: String = LocalDate.now().toString()
    )

    // ============================================================
    // Инициализация
    // ============================================================
    fun init() {
        println("[VectorManager] Инициализация...")
        scope.launch { processQueue() }
        scope.launch { reindexOnStartup() }
    }

    // ============================================================
    // Добавление в очередь
    // ============================================================
    fun queueSave(nodeId: String, text: String, layer: String) {
        val priority = when (layer) {
            "daily" -> 1
            "current_week" -> 2
            "older_weekly" -> 3
            "quarters" -> 4
            "archive" -> 5
            else -> 6
        }
        synchronized(vectorQueue) {
            vectorQueue.add(VectorTask(nodeId, text, layer, priority))
            pendingCount++
        }
        println("[VectorManager] Добавлен в очередь: $layer (приоритет $priority)")
    }

    // ============================================================
    // Обработка очереди (фоновая корутина)
    // ============================================================
    private suspend fun processQueue() {
        while (true) {
            val task: VectorTask? = synchronized(vectorQueue) {
                val sorted = vectorQueue.sortedBy { it.priority }
                if (sorted.isNotEmpty()) {
                    val t = sorted.first()
                    vectorQueue.remove(t)
                    pendingCount--
                    t
                } else null
            }
            if (task != null) processTask(task)
            if (task == null) delay(1000)
        }
    }

    private suspend fun processTask(task: VectorTask) {
        currentLayer = task.layer
        println("[VectorManager] Обработка: ${task.layer} (node: ${task.nodeId})")

        val vector = computeDummyVector(task.text)

        val record = VectorRecord(
            id = "vec_${task.nodeId}_${task.timestamp}",
            nodeId = task.nodeId,
            layer = task.layer,
            vector = vector,
            textPreview = task.text.take(100),
            timestamp = task.timestamp,
            priority = task.priority
        )

        synchronized(vectorsInRam) {
            vectorsInRam.removeAll { it.nodeId == task.nodeId }
            vectorsInRam.add(record)
            completedCount++
        }

        currentLayer = "idle"
        println("[VectorManager] Готово: ${task.layer} ✓ (всего векторов: ${vectorsInRam.size})")
    }

    // ============================================================
    // Пересчёт при старте
    // ============================================================
    private suspend fun reindexOnStartup() {
        println("[VectorManager] Пересчёт векторов при старте...")
        val dailyDir = File("$basePath/storage/daily")
        if (dailyDir.exists()) {
            dailyDir.listFiles()?.sortedByDescending { it.name }?.forEach { file ->
                val text = file.readText().take(500)
                queueSave("daily_${file.nameWithoutExtension}", text, "daily")
            }
        }
        val weeklyDir = File("$basePath/storage/weekly")
        if (weeklyDir.exists()) {
            val currentWeek = weeklyDir.listFiles()?.maxByOrNull { it.name }
            if (currentWeek != null) {
                val text = currentWeek.readText().take(500)
                queueSave("week_${currentWeek.nameWithoutExtension}", text, "current_week")
            }
        }
        println("[VectorManager] Пересчёт завершён ✓")
    }

    // ============================================================
    // Поиск по вектору
    // ============================================================
    fun searchByVector(queryVector: FloatArray): List<SearchResult> {
        val results = mutableListOf<SearchResult>()
        synchronized(vectorsInRam) {
            val sortedVectors = vectorsInRam.sortedBy { it.priority }
            for (record in sortedVectors) {
                val score = cosineSimilarity(queryVector, record.vector)
                if (score > 0.5) {
                    val isFlashback = (record.layer == "archive" && score > 0.9)
                    results.add(SearchResult(record.textPreview, record.layer, score, isFlashback))
                }
            }
        }
        return results.sortedByDescending { it.score }
    }

    // ============================================================
    // Поиск по тексту
    // ============================================================
    fun searchByText(query: String): List<SearchResult> {
        return searchByVector(computeDummyVector(query))
    }

    // ============================================================
    // Статус очереди
    // ============================================================
    fun getQueueStatus(): QueueStatus {
        val remaining: List<String>
        synchronized(vectorQueue) { remaining = vectorQueue.map { it.layer }.distinct() }
        return QueueStatus(currentLayer, pendingCount, completedCount, remaining)
    }

    // ============================================================
    // Полный пересчёт
    // ============================================================
    fun reindexAll(): String {
        println("[VectorManager] Полный пересчёт...")
        synchronized(vectorsInRam) { vectorsInRam.clear() }
        completedCount = 0
        scope.launch { reindexOnStartup() }
        return "success"
    }

    // ============================================================
    // Вычисление вектора (dummy — замена ONNX all-MiniLM-L6-v2)
    // ============================================================
    private fun computeDummyVector(text: String): FloatArray {
        val dim = 64
        val vector = FloatArray(dim)
        for ((i, c) in text.withIndex()) {
            vector[i % dim] += c.code.toFloat() / 1000f
        }
        val norm = sqrt(vector.sumOf { (it * it).toDouble() }).toFloat()
        if (norm > 0) for (i in vector.indices) vector[i] /= norm
        return vector
    }

    // ============================================================
    // Косинусное сходство
    // ============================================================
    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var dotProduct = 0f; var normA = 0f; var normB = 0f
        for (i in a.indices) {
            dotProduct += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denominator = sqrt(normA.toDouble() * normB.toDouble()).toFloat()
        return if (denominator > 0) dotProduct / denominator else 0f
    }

    fun getAllVectors(): List<VectorRecord> = synchronized(vectorsInRam) { vectorsInRam.toList() }
}
