package com.ivanklaw.memory.plugins.web_search

interface WebSearchProvider {
    suspend fun search(query: String): List<WebResult>
}

data class WebResult(
    val title: String,
    val url: String,
    val snippet: String
)
