package com.lumen.shared.tools

interface AgentTool {
    val name: String
    val description: String
    val parameterDescription: String
    val iconEmoji: String

    suspend fun execute(parameters: Map<String, String>): ToolResult
}

data class ToolResult(
    val content: String,
    val isError: Boolean = false,
)
