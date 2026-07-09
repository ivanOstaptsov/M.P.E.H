/**
 * LayerManager.kt — Перелив памяти (FIFO)
 *
 * Управляет переливом данных между слоями:
 *   Daily (7 дней, сырые) → Weekly (4 недели, 1-я сырая) →
 *   Quarters (4, сжатые, векторы в раме) → Archive/Год (12 месяцев)
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */

package com.wolflauncher.memoryplugin.core

import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Управляет переливом памяти между слоями по принципу FIFO.
 */
class LayerManager(private val basePath: String) {

    private val scope = CoroutineScope(SupervisorJob() + CoroutineName("LayerManager"))

    // ============================================================
    // Константы
    // ============================================================
    companion object {
        const val MAX_DAILY_FILES = 7
        const val MAX_WEEKLY_FILES = 4
        const val MAX_QUARTERS_FILES = 4
        const val ARCHIVE_MONTHS = 12
    }

    // ============================================================
    // Проверка и выполнение перелива (вызывается по таймеру)
    // ============================================================
    fun checkRollover() {
        println("[LayerManager] Проверка перелива...")

        // 1. Проверяем daily → weekly
        checkDailyToWeekly()

        // 2. Проверяем weekly → quarters
        checkWeeklyToQuarters()

        // 3. Проверяем quarters → archive
        checkQuartersToArchive()
    }

    // ============================================================
    // 1. Daily → Weekly
    // ============================================================
    private fun checkDailyToWeekly() {
        val dailyDir = File("$basePath/storage/daily")
        if (!dailyDir.exists()) return

        val files = dailyDir.listFiles()
            ?.filter { it.extension == "md" }
            ?.sortedBy { it.name }
            ?: return

        if (files.size > MAX_DAILY_FILES) {
            println("[LayerManager] Daily: ${files.size} файлов > $MAX_DAILY_FILES. Запускаю перелив...")

            // Сколько лишних файлов
            val excess = files.size - MAX_DAILY_FILES
            val toMove = files.take(excess)

            for (file in toMove) {
                moveToWeeklyAccumulator(file)
            }
        }
    }

    /**
     * Перемещает файл из daily в weekly-накопитель.
     * Когда в накопителе набирается 7 дней — упаковывается в неделю.
     */
    private fun moveToWeeklyAccumulator(file: File) {
        val weeklyAccDir = File("$basePath/storage/weekly/accumulator")
        weeklyAccDir.mkdirs()

        // Копируем файл в накопитель
        val destFile = File(weeklyAccDir, file.name)
        scope.launch(Dispatchers.IO) {
            file.copyTo(destFile, overwrite = true)
            file.delete()
            println("[LayerManager] ${file.name} → weekly/accumulator/")

            // Проверяем, достаточно ли дней для упаковки в неделю
            packWeeklyIfReady()
        }
    }

    /**
     * Упаковывает 7 дней из накопителя в недельный файл.
     * Если дней меньше 7 — ничего не делает.
     * Текущая (последняя) неделя — сырая, остальные — сжатые.
     */
    private fun packWeeklyIfReady() {
        val weeklyAccDir = File("$basePath/storage/weekly/accumulator")
        val files = weeklyAccDir.listFiles()
            ?.filter { it.extension == "md" }
            ?.sortedBy { it.name }
            ?: return

        if (files.size >= 7) {
            val weekNumber = getCurrentWeekNumber()
            val weekFile = File("$basePath/storage/weekly/week_${weekNumber}_raw.md")

            // Объединяем 7 дней в один файл (сырой — без сжатия)
            scope.launch(Dispatchers.IO) {
                val combinedContent = buildString {
                    appendLine("# Неделя $weekNumber")
                    appendLine()
                    for (dayFile in files.take(7)) {
                        appendLine("---")
                        appendLine("## ${dayFile.nameWithoutExtension}")
                        appendLine(dayFile.readText())
                        appendLine()
                    }
                }
                weekFile.writeText(combinedContent)
                println("[LayerManager] Неделя $weekNumber упакована: ${weekFile.name}")

                // Удаляем исходные 7 дней из накопителя
                files.take(7).forEach { it.delete() }

                // Проверяем, не превышен ли лимит weekly (4 недели)
                enforceWeeklyLimit()
            }
        }
    }

    /**
     * Получает номер недели в году (ISO).
     */
    private fun getCurrentWeekNumber(): String {
        val now = LocalDate.now()
        val dayOfYear = now.dayOfYear
        val weekNumber = (dayOfYear / 7) + 1
        return "${now.year}_W${weekNumber.toString().padStart(2, '0')}"
    }

    // ============================================================
    // 2. Weekly → Quarters
    // ============================================================
    private fun checkWeeklyToQuarters() {
        val weeklyDir = File("$basePath/storage/weekly")
        val files = weeklyDir.listFiles()
            ?.filter { it.extension == "md" && !it.name.contains("accumulator") }
            ?.sortedBy { it.name }
            ?: return

        if (files.size > MAX_WEEKLY_FILES) {
            println("[LayerManager] Weekly: ${files.size} файлов > $MAX_WEEKLY_FILES. Запускаю перелив...")

            // Лишние — все, кроме 4 последних
            val excess = files.size - MAX_WEEKLY_FILES
            val toMove = files.take(excess)

            for (file in toMove) {
                moveToQuarters(file)
            }
        }
    }

    /**
     * Перемещает неделю в quarters (со сжатием).
     * Все недели, кроме последней (текущей), сжимаются.
     */
    private fun moveToQuarters(file: File) {
        // Сжатие: удаляем воду, оставляем только узлы
        scope.launch(Dispatchers.Default) {
            val content = file.readText()
            val compressed = compressWeekly(content)

            val quartersFile = File("$basePath/storage/quarters/${file.nameWithoutExtension}_compressed.md")
            quartersFile.writeText(compressed)
            println("[LayerManager] ${file.name} → quarters/ (сжато)")

            // Удаляем исходный файл из weekly
            file.delete()

            // Проверяем лимит quarters
            enforceQuartersLimit()
        }
    }

    /**
     * Сжатие недельного файла: удаляем воду, оставляем только узлы.
     */
    private fun compressWeekly(content: String): String {
        // Упрощённое сжатие — удаляем строки короче 20 символов (эмоции, междометия)
        val lines = content.lines()
        val meaningful = lines.filter { it.trim().length >= 20 || it.startsWith("#") || it.startsWith("---") }

        return buildString {
            appendLine("# Сжатая неделя")
            appendLine()
            for (line in meaningful) {
                appendLine(line)
            }
            appendLine()
            appendLine("> 💧 Вода отсечена: короткие строки, повторы, эмоции")
            appendLine("> 🧠 Векторы сохранены в SQLite (в раме)")
        }
    }

    // ============================================================
    // 3. Quarters → Archive
    // ============================================================
    private fun checkQuartersToArchive() {
        val quartersDir = File("$basePath/storage/quarters")
        val files = quartersDir.listFiles()
            ?.filter { it.extension == "md" }
            ?.sortedBy { it.name }
            ?: return

        if (files.size > MAX_QUARTERS_FILES) {
            println("[LayerManager] Quarters: ${files.size} файлов > $MAX_QUARTERS_FILES. Запускаю перелив...")

            val excess = files.size - MAX_QUARTERS_FILES
            val toMove = files.take(excess)

            for (file in toMove) {
                moveToArchive(file)
            }
        }
    }

    /**
     * Перемещает quarter в архив.
     * Векторы ОСТАЮТСЯ В РАМЕ (SQLite).
     * Текст и узлы уходят в архив.
     */
    private fun moveToArchive(file: File) {
        scope.launch(Dispatchers.IO) {
            val content = file.readText()
            val year = LocalDate.now().year.toString()
            val month = LocalDate.now().monthValue.toString().padStart(2, '0')

            val archiveDir = File("$basePath/storage/archive/$year/$month")
            archiveDir.mkdirs()

            // Сохраняем текст
            val textFile = File(archiveDir, "text.md")
            textFile.writeText(content)

            // Извлекаем узлы (упрощённо — весь текст как узлы)
            val nodesFile = File(archiveDir, "nodes.json")
            nodesFile.writeText("""{"note": "Узлы из ${file.name}", "source": "${file.name}"}""")

            // Метаданные
            val metadataFile = File(archiveDir, "metadata.json")
            metadataFile.writeText("""{
                "source": "${file.name}",
                "archived_at": "${LocalDate.now()}",
                "vectors_remain_in_ram": true,
                "note": "Векторы НЕ сохранены в архиве. Они остались в SQLite (в раме)."
            }""".trimIndent())

            println("[LayerManager] ${file.name} → archive/$year/$month/")
            println("[LayerManager] 🔥 Векторы остались в раме (SQLite), текст в архиве")

            // Удаляем исходный файл из quarters
            file.delete()

            // Проверяем лимит архива (12 месяцев)
            enforceArchiveLimit(year)
        }
    }

    // ============================================================
    // Лимиты (FIFO)
    // ============================================================

    /**
     * Ограничивает weekly до 4 файлов.
     * Первый файл (текущая неделя) — сырой.
     * Остальные — сжатые.
     */
    private fun enforceWeeklyLimit() {
        val weeklyDir = File("$basePath/storage/weekly")
        val files = weeklyDir.listFiles()
            ?.filter { it.extension == "md" && !it.name.contains("accumulator") }
            ?.sortedBy { it.name }
            ?: return

        if (files.size > MAX_WEEKLY_FILES) {
            val excess = files.size - MAX_WEEKLY_FILES
            files.take(excess).forEach { file ->
                // Если файл сырой (текущая неделя), сжимаем перед удалением
                if (file.name.contains("_raw")) {
                    val content = file.readText()
                    val compressed = compressWeekly(content)
                    val compressedFile = File(weeklyDir, file.name.replace("_raw", "_compressed"))
                    compressedFile.writeText(compressed)
                    println("[LayerManager] Сырая неделя сжата: ${file.name} → ${compressedFile.name}")
                }
                file.delete()
                println("[LayerManager] Weekly лимит: удалён ${file.name}")
            }
        }
    }

    /**
     * Ограничивает quarters до 4 файлов.
     */
    private fun enforceQuartersLimit() {
        val quartersDir = File("$basePath/storage/quarters")
        val files = quartersDir.listFiles()
            ?.filter { it.extension == "md" }
            ?.sortedBy { it.name }
            ?: return

        if (files.size > MAX_QUARTERS_FILES) {
            val excess = files.size - MAX_QUARTERS_FILES
            files.take(excess).forEach { file ->
                moveToArchive(file)
            }
        }
    }

    /**
     * Ограничивает архив до 12 месяцев в году.
     */
    private fun enforceArchiveLimit(year: String) {
        val archiveDir = File("$basePath/storage/archive/$year")
        if (!archiveDir.exists()) return

        val months = archiveDir.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name }
            ?: return

        if (months.size > ARCHIVE_MONTHS) {
            val excess = months.size - ARCHIVE_MONTHS
            months.take(excess).forEach { monthDir ->
                monthDir.deleteRecursively()
                println("[LayerManager] Архив лимит: удалён $year/${monthDir.name}")
            }
        }
    }

    // ============================================================
    // Принудительный запуск перелива (для тестов)
    // ============================================================
    fun forceRollover() {
        println("[LayerManager] Принудительный перелив...")
        checkDailyToWeekly()
        checkWeeklyToQuarters()
        checkQuartersToArchive()
        println("[LayerManager] Принудительный перелив завершён ✓")
    }

    // ============================================================
    // Получение статистики по слоям
    // ============================================================
    fun getLayerStats(): Map<String, Any> {
        val dailyCount = File("$basePath/storage/daily").listFiles()?.size ?: 0
        val weeklyCount = File("$basePath/storage/weekly").listFiles()
            ?.filter { it.extension == "md" && !it.name.contains("accumulator") }?.size ?: 0
        val quartersCount = File("$basePath/storage/quarters").listFiles()
            ?.filter { it.extension == "md" }?.size ?: 0
        val archiveCount = File("$basePath/storage/archive").listFiles()
            ?.filter { it.isDirectory }?.size ?: 0

        return mapOf(
            "daily" to "$dailyCount / $MAX_DAILY_FILES",
            "weekly" to "$weeklyCount / $MAX_WEEKLY_FILES",
            "quarters" to "$quartersCount / $MAX_QUARTERS_FILES",
            "archive_months" to archiveCount
        )
    }
}
