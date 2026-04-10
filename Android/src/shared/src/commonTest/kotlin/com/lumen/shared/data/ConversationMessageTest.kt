package com.lumen.shared.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConversationMessageTest {
	@Test
	fun userMessage_hasCorrectRole() {
		val msg = ConversationMessage.user("hello")
		assertEquals(MessageRole.USER, msg.role)
		assertEquals("hello", msg.content)
	}

	@Test
	fun assistantMessage_hasCorrectRole() {
		val msg = ConversationMessage.assistant("response")
		assertEquals(MessageRole.ASSISTANT, msg.role)
	}

	@Test
	fun imageMessage_storesBytes() {
		val bytes = byteArrayOf(1, 2, 3)
		val msg = ConversationMessage.userWithImage("describe this", bytes)
		assertEquals(bytes, msg.imageBytes)
		assertTrue(msg.hasImage)
	}
}
