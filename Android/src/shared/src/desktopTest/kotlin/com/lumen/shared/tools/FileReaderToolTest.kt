package com.lumen.shared.tools

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileReaderToolTest {

    private val tool = FileReaderTool()
    private val homeDir = File(System.getProperty("user.home"))
    private val testDir = File(homeDir, ".lumen-test-${System.nanoTime()}")

    init {
        testDir.mkdirs()
    }

    @AfterTest
    fun cleanup() {
        testDir.deleteRecursively()
    }

    @Test
    fun reads_file_within_home() = runTest {
        val file = File(testDir, "test.txt")
        file.writeText("Hello, world!")
        val result = tool.execute(mapOf("path" to file.absolutePath))
        assertFalse(result.isError)
        assertTrue(result.content.contains("Hello, world!"))
    }

    @Test
    fun rejects_file_outside_home() = runTest {
        val result = tool.execute(mapOf("path" to "/etc/hostname"))
        assertTrue(result.isError)
        assertTrue(result.content.contains("Access denied"))
    }

    @Test
    fun rejects_missing_file() = runTest {
        val result = tool.execute(mapOf("path" to "${testDir.absolutePath}/nonexistent.txt"))
        assertTrue(result.isError)
        assertTrue(result.content.contains("File not found"))
    }

    @Test
    fun rejects_directory() = runTest {
        val result = tool.execute(mapOf("path" to testDir.absolutePath))
        assertTrue(result.isError)
        assertTrue(result.content.contains("Not a regular file"))
    }

    @Test
    fun rejects_denied_patterns() = runTest {
        val envFile = File(testDir, "secrets.env")
        envFile.writeText("SECRET=value")
        val result = tool.execute(mapOf("path" to envFile.absolutePath))
        assertTrue(result.isError)
        assertTrue(result.content.contains("Access denied"))
    }

    @Test
    fun rejects_oversized_file() = runTest {
        val bigFile = File(testDir, "big.txt")
        bigFile.writeBytes(ByteArray(51 * 1024)) // 51KB
        val result = tool.execute(mapOf("path" to bigFile.absolutePath))
        assertTrue(result.isError)
        assertTrue(result.content.contains("too large"))
    }

    @Test
    fun missing_path_returns_error() = runTest {
        val result = tool.execute(emptyMap())
        assertTrue(result.isError)
        assertTrue(result.content.contains("No path"))
    }
}
