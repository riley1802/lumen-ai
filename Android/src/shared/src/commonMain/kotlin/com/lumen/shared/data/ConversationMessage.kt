package com.lumen.shared.data

import kotlinx.serialization.Serializable

enum class MessageRole { USER, ASSISTANT, SYSTEM }

@Serializable
data class ConversationMessage(
	val role: MessageRole,
	val content: String,
	val imageBytes: ByteArray? = null,
	val isThinking: Boolean = false,
) {
	val hasImage: Boolean get() = imageBytes != null

	companion object {
		fun user(text: String) = ConversationMessage(MessageRole.USER, text)
		fun assistant(text: String) = ConversationMessage(MessageRole.ASSISTANT, text)
		fun system(text: String) = ConversationMessage(MessageRole.SYSTEM, text)
		fun userWithImage(text: String, image: ByteArray) =
			ConversationMessage(MessageRole.USER, text, imageBytes = image)
	}

	override fun equals(other: Any?): Boolean {
		if (this === other) return true
		if (other !is ConversationMessage) return false
		return role == other.role &&
			content == other.content &&
			imageBytes.contentEquals(other.imageBytes ?: ByteArray(0)) &&
			isThinking == other.isThinking
	}

	override fun hashCode(): Int {
		var result = role.hashCode()
		result = 31 * result + content.hashCode()
		result = 31 * result + (imageBytes?.contentHashCode() ?: 0)
		return result
	}
}
