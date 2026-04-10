package com.lumen.shared.tools

import java.io.File

class FileReaderTool : AgentTool {
    override val name = "read_file"
    override val description = "Read the contents of a local text file. Limited to files under 50KB in the user's home directory."
    override val parameterDescription = "path: absolute or relative file path"
    override val iconEmoji = "\uD83D\uDCC4"

    override suspend fun execute(parameters: Map<String, String>): ToolResult {
        val path = parameters["path"]
            ?: return ToolResult("No path provided", isError = true)

        val homeDir = System.getProperty("user.home")
            ?: return ToolResult("Cannot determine home directory", isError = true)

        val file = File(path).let {
            if (it.isAbsolute) it else File(homeDir, path)
        }

        val canonical = file.canonicalFile
        val homeCanonical = File(homeDir).canonicalFile

        if (!canonical.path.startsWith(homeCanonical.path)) {
            return ToolResult("Access denied: file must be within your home directory", isError = true)
        }

        if (DENIED_PATTERNS.any { it.matches(canonical.path) }) {
            return ToolResult("Access denied: cannot read sensitive files", isError = true)
        }

        if (!canonical.exists()) {
            return ToolResult("File not found: ${canonical.path}", isError = true)
        }

        if (!canonical.isFile) {
            return ToolResult("Not a regular file: ${canonical.path}", isError = true)
        }

        if (canonical.length() > MAX_SIZE_BYTES) {
            return ToolResult("File too large: ${canonical.length()} bytes (max ${MAX_SIZE_BYTES / 1024}KB)", isError = true)
        }

        return try {
            val content = canonical.readText()
            ToolResult("File: ${canonical.name} (${canonical.length()} bytes)\n\n$content")
        } catch (e: Exception) {
            ToolResult("Error reading file: ${e.message}", isError = true)
        }
    }

    companion object {
        private const val MAX_SIZE_BYTES = 50 * 1024L
        private val DENIED_PATTERNS = listOf(
            Regex(".*\\.key$"),
            Regex(".*\\.pem$"),
            Regex(".*password.*", RegexOption.IGNORE_CASE),
            Regex(".*\\.env$"),
            Regex(".*/.ssh/.*"),
            Regex(".*/.gnupg/.*"),
            Regex(".*\\.keystore$"),
            Regex(".*\\.jks$"),
        )
    }
}
