package com.wolflauncher.memoryplugin.core

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.LongBuffer
import java.nio.file.Files

class EmbeddingModel(private val modelPath: String, private val vocabPath: String) {
    private val env = OrtEnvironment.getEnvironment()
    private lateinit var session: OrtSession
    private lateinit var vocab: Map<String, Int>

    init {
        loadModel()
        loadVocab()
    }

    private fun loadModel() {
        val modelFile = File(modelPath)
        if (!modelFile.exists()) {
            throw IllegalArgumentException("Модель не найдена: $modelPath")
        }
        session = env.createSession(modelFile.toString())
        println("[EmbeddingModel] Модель загружена: ${modelFile.name}")
    }

    private fun loadVocab() {
        val vocabFile = File(vocabPath)
        if (!vocabFile.exists()) {
            throw IllegalArgumentException("Словарь не найден: $vocabPath")
        }
        vocab = Files.readAllLines(vocabFile.toPath())
            .mapIndexed { index, word -> word to index }
            .toMap()
        println("[EmbeddingModel] Словарь загружен: ${vocab.size} токенов")
    }

    fun encode(text: String): FloatArray {
    val tokens = text.lowercase().split(Regex("[\\s,.;:!?]+")).filter { it.isNotBlank() }
    val tokenIds = tokens.mapNotNull { vocab[it] }.take(128)

    if (tokenIds.isEmpty()) {
        return FloatArray(384) { 0f }
    }

    val inputData = tokenIds.map { it.toLong() }.toLongArray()
    val maskData = LongArray(inputData.size) { 1L } // маска: 1 — реальный токен

    val inputTensor = OnnxTensor.createTensor(
        env,
        LongBuffer.wrap(inputData),
        longArrayOf(1, inputData.size.toLong())
    )

    val maskTensor = OnnxTensor.createTensor(
        env,
        LongBuffer.wrap(maskData),
        longArrayOf(1, maskData.size.toLong())
    )

    val results = session.run(mapOf(
        "input_ids" to inputTensor,
        "attention_mask" to maskTensor
    ))

    val output = results.get("sentence_embedding").get().value as Array<FloatArray>
    val vector = output[0]

    inputTensor.close()
    maskTensor.close()
    results.close()

    return vector
}

    fun close() {
        session.close()
        env.close()
    }
}
