package com.ivanklaw.memory.plugins.web_search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

class SearXNGProvider : WebSearchProvider {
    private val instances = listOf(
        "https://searx.be",
        "https://search.snopyta.org"
    )

    override suspend fun search(query: String): List<WebResult> = withContext(Dispatchers.IO) {
        for (instance in instances) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "$instance/search?q=$encoded&format=json"
                val response = java.net.URL(url).readText()
                return@withContext parseResponse(response)
            } catch (e: Exception) {
                // пробуем следующий инстанс
            }
        }
        emptyList()
    }

    private fun parseResponse(json: String): List<WebResult> {
        val results = mutableListOf<WebResult>()
        val pattern = Regex("\"title\":\"([^\"]+)\",\"url\":\"([^\"]+)\",\"content\":\"([^\"]+)\"")
        pattern.findAll(json).forEach { match ->
            val title = match.groupValues[1]
            val url = match.groupValues[2]
            val snippet = match.groupValues[3]
            results.add(WebResult(title, url, snippet))
        }
        return results
    }
}
