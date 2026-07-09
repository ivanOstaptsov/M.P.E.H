package com.ivan.memoryplugin

import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.time.LocalDate
import java.nio.ByteBuffer

class VectorDatabase(private val dbPath: String) {
    private lateinit var connection: Connection

    fun init() {
        connection = DriverManager.getConnection("jdbc:sqlite:$dbPath")
        createTables()
        println("[VectorDatabase] База данных инициализирована: $dbPath")
    }

    private fun createTables() {
        val stmt = connection.createStatement()
        stmt.execute("""
            CREATE TABLE IF NOT EXISTS vectors (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                node_id TEXT NOT NULL,
                vector BLOB NOT NULL,
                timestamp TEXT NOT NULL
            )
        """)
        stmt.close()
        println("[VectorDatabase] Таблица vectors создана/проверена")
    }

    fun saveVector(nodeId: String, vector: FloatArray) {
        val sql = "INSERT INTO vectors (node_id, vector, timestamp) VALUES (?, ?, ?)"
        val pstmt: PreparedStatement = connection.prepareStatement(sql)
        pstmt.setString(1, nodeId)
        pstmt.setBytes(2, floatArrayToByteArray(vector))
        pstmt.setString(3, LocalDate.now().toString())
        pstmt.executeUpdate()
        pstmt.close()
        println("[VectorDatabase] Вектор сохранён для узла: $nodeId")
    }

    fun searchByVector(query: FloatArray): List<Map<String, Any>> {
        val results = mutableListOf<Map<String, Any>>()
        val stmt = connection.createStatement()
        val rs = stmt.executeQuery("SELECT node_id, vector FROM vectors")
        while (rs.next()) {
            val nodeId = rs.getString("node_id")
            val bytes = rs.getBytes("vector")
            val vector = byteArrayToFloatArray(bytes)
            val similarity = cosineSimilarity(query, vector)
            if (similarity > 0.5) {
                results.add(mapOf(
                    "node_id" to nodeId,
                    "similarity" to similarity
                ))
            }
        }
        rs.close()
        stmt.close()
        return results
    }

    private fun floatArrayToByteArray(vector: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(vector.size * 4)
        buffer.asFloatBuffer().put(vector)
        return buffer.array()
    }

    private fun byteArrayToFloatArray(bytes: ByteArray): FloatArray {
        val buffer = ByteBuffer.wrap(bytes)
        val floatBuffer = buffer.asFloatBuffer()
        val vector = FloatArray(floatBuffer.remaining())
        floatBuffer.get(vector)
        return vector
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        return if (normA == 0f || normB == 0f) 0f else dot / (Math.sqrt(normA.toDouble()) * Math.sqrt(normB.toDouble())).toFloat()
    }

    fun close() {
        connection.close()
        println("[VectorDatabase] Соединение с БД закрыто")
    }
}
