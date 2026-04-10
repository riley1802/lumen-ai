package com.lumen.shared.tools

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToolRegistryTest {

    private val registry = ToolRegistry()

    @Test
    fun getTool_returns_registered_tool() {
        assertNotNull(registry.getTool("wikipedia"))
        assertNotNull(registry.getTool("web_search"))
        assertNotNull(registry.getTool("calculator"))
        assertNotNull(registry.getTool("read_file"))
    }

    @Test
    fun getTool_returns_null_for_unknown() {
        assertNull(registry.getTool("nonexistent_tool"))
    }

    @Test
    fun generateSystemPrompt_includes_all_tools() {
        val prompt = registry.generateSystemPrompt()
        assertTrue(prompt.contains("wikipedia"))
        assertTrue(prompt.contains("web_search"))
        assertTrue(prompt.contains("calculator"))
        assertTrue(prompt.contains("read_file"))
        assertTrue(prompt.contains("Available tools:"))
    }

    @Test
    fun default_tools_contains_four_tools() {
        assertEquals(4, registry.tools.size)
    }

    @Test
    fun each_tool_has_required_fields() {
        registry.tools.forEach { tool ->
            assertTrue(tool.name.isNotBlank(), "Tool name should not be blank")
            assertTrue(tool.description.isNotBlank(), "Tool description should not be blank")
            assertTrue(tool.parameterDescription.isNotBlank(), "Tool parameterDescription should not be blank")
            assertTrue(tool.iconEmoji.isNotBlank(), "Tool iconEmoji should not be blank")
        }
    }
}
