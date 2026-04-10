package com.lumen.shared.tools

import java.net.URLEncoder

class WikipediaTool : AgentTool {
    override val name = "wikipedia"
    override val description = "Search Wikipedia. Returns a summary of the top result."
    override val parameterDescription = "query: search terms"
    override val iconEmoji = "\uD83D\uDCD6"

    override suspend fun execute(parameters: Map<String, String>): ToolResult {
        val query = parameters["query"]
            ?: return ToolResult("No query provided", isError = true)
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = java.net.URL("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
            val response = url.readText()
            val extract = Regex("\"extract\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .find(response)?.groupValues?.get(1)
            val text = extract
                ?.replace("\\n", "\n")
                ?.replace("\\\"", "\"")
                ?: "No summary found for: $query"
            ToolResult(text)
        } catch (e: Exception) {
            ToolResult("Wikipedia error: ${e.message}", isError = true)
        }
    }
}
