package com.ivan.memoryplugin
/**
 * Main.kt — Точка входа плагина памяти
 *
 * Инициализирует MemoryCore, запускает все модули,
 * демонстрирует работу save/search/vector.
 *
 * (c) 2026 WolfLauncher / IvanKlaw
 */


import kotlinx.coroutines.*

@OptIn(DelicateCoroutinesApi::class)
fun main() = runBlocking {
    println("""
        ╔══════════════════════════════════════╗
        ║     🐺 M.P.E.H. v2.0                 ║
        ║     Memory Plugin/Engine-Hybrid      ║
        ║     © 2026 Ivan (WolfLauncher)       ║
        ╚══════════════════════════════════════╝
    """.trimIndent())

    // Инициализируем ядро
    val memoryCore = MemoryCore("/home/data/plugins/MemoryPlugin")
    memoryCore.init()

    println("\n✅ Плагин инициализирован. Все модули запущены.\n")

    // Демонстрация save
    println("📝 Тест save()...")
    memoryCore.save(
        "Обсуждали выбор рабочего авто. Ducato — вместительный фургон, " +
        "но дорогой. Нужен для работы, потом легковушка для души.",
        mapOf("topic" to "auto", "source" to "чат")
    )
    memoryCore.save(
        "Сегодня смотрели цены на Ducato на OLX. Новые от 3.5 млн, " +
        "бу от 1.8 млн. Надо смотреть пробег и дизель.",
        mapOf("topic" to "auto", "source" to "olx")
    )
    memoryCore.save(
        "Марьяна говорит, что лучше взять гранту новую, чем бу фургон. " +
        "Но для работы нужен именно фургон.",
        mapOf("topic" to "family", "source" to "разговор")
    )
    println("✅ Тест save() завершён.\n")

    // Демонстрация поиска
    println("🔍 Тест search(\"Ducato\")...")
    val results = memoryCore.search("Ducato")
    println("Найдено результатов: ${results.size}")
    for (r in results) {
        println("  - [${r["type"]}] ${r["id"]}: ${r["snippet"]?.toString()?.take(100)}...")
    }
    println()

    // Демонстрация статистики
    println("📊 Статистика памяти:")
    val stats = memoryCore.getMemoryStats()
    println("  Узлов: ${stats["total_nodes"]}")
    println("  Daily файлов: ${stats["daily_files"]}")
    println("  Hot topics: ${stats["hot_topics"]}")
    println("  Векторов: ${(stats["vector_stats"] as? Map<*, *>)?.get("total_vectors") ?: 0}")
    println()

    println("🐺 Плагин работает. Фоновые задачи активны.")
    println("Нажми Ctrl+C для остановки.\n")

    // Держим процесс живым для фоновых задач
    while (true) {
        delay(10000)
    }
}
