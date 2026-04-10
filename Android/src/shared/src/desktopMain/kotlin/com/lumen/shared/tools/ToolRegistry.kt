package com.lumen.shared.tools

class ToolRegistry(val tools: List<AgentTool> = defaultTools()) {
    private val toolMap = tools.associateBy { it.name }

    fun getTool(name: String): AgentTool? = toolMap[name]

    fun generateSystemPrompt(): String = buildString {
        appendLine("You are an AI assistant with access to tools. When you need to use a tool, output a JSON block like this:")
        appendLine("```tool")
        appendLine("""{"tool": "tool_name", "param": "value"}""")
        appendLine("```")
        appendLine()
        appendLine("Available tools:")
        tools.forEach { tool ->
            appendLine("- ${tool.name}: ${tool.description} Parameter: ${tool.parameterDescription}")
        }
        appendLine()
        appendLine("Always explain what you're doing before and after using a tool.")
    }

    companion object {
        fun defaultTools(): List<AgentTool> = listOf(
            WikipediaTool(),
            WebSearchTool(),
            CalculatorTool(),
            FileReaderTool(),
        )
    }
}
