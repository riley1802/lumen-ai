package com.lumen.shared.tools

import java.net.URLEncoder

class WebSearchTool : AgentTool {
    override val name = "web_search"
    override val description = "Search the web using DuckDuckGo. Returns a summary and related topics."
    override val parameterDescription = "query: search terms"
    override val iconEmoji = "\uD83D\uDD0D"

    override suspend fun execute(parameters: Map<String, String>): ToolResult {
        val query = parameters["query"]
            ?: return ToolResult("No query provided", isError = true)
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = java.net.URL("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1")
            val response = url.readText()
            val result = parseResponse(response, query)
            ToolResult(result)
        } catch (e: Exception) {
            ToolResult("Web search error: ${e.message}", isError = true)
        }
    }

    private fun parseResponse(json: String, query: String): String {
        val heading = extractField(json, "Heading")
        val abstractText = extractField(json, "AbstractText")
        val abstractSource = extractField(json, "AbstractSource")

        val parts = mutableListOf<String>()

        if (heading.isNotBlank() && abstractText.isNotBlank()) {
            parts.add("## $heading")
            parts.add(abstractText)
            if (abstractSource.isNotBlank()) {
                parts.add("Source: $abstractSource")
            }
        }

        val topics = extractRelatedTopics(json)
        if (topics.isNotEmpty()) {
            parts.add("\nRelated:")
            topics.take(5).forEach { parts.add("- $it") }
        }

        return if (parts.isEmpty()) {
            "No instant results found for: $query. Try rephrasing your search."
        } else {
            parts.joinToString("\n")
        }
    }

    private fun extractField(json: String, field: String): String {
        val regex = Regex("\"$field\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        return regex.find(json)?.groupValues?.get(1)
            ?.replace("\\n", "\n")
            ?.replace("\\\"", "\"")
            ?: ""
    }

    private fun extractRelatedTopics(json: String): List<String> {
        val topicRegex = Regex("\"Text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        return topicRegex.findAll(json)
            .map { it.groupValues[1].replace("\\n", "\n").replace("\\\"", "\"") }
            .filter { it.isNotBlank() && it.length > 10 }
            .toList()
    }
}
