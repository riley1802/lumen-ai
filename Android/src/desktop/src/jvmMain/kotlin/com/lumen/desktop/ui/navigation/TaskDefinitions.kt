package com.lumen.desktop.ui.navigation

enum class TaskCategory { LLM, EXPERIMENTAL }

enum class TaskIconGradient { RED, GREEN, BLUE, YELLOW }

data class TaskDefinition(
	val id: String,
	val title: String,
	val description: String,
	val iconEmoji: String,
	val iconGradient: TaskIconGradient,
	val modelCount: Int,
	val category: TaskCategory,
	val isFeatured: Boolean = false,
	val recommendedModels: List<String> = emptyList(),
)

val ALL_TASKS = listOf(
	TaskDefinition(
		id = "chat",
		title = "AI Chat",
		description = "Multi-turn conversations with optional thinking mode",
		iconEmoji = "\uD83D\uDCAC",
		iconGradient = TaskIconGradient.BLUE,
		modelCount = 8,
		category = TaskCategory.LLM,
		isFeatured = true,
		recommendedModels = listOf(
			"gemma3:4b", "gemma3:12b", "llama3.2:3b", "llama3.2:8b",
			"qwen2.5:7b", "mistral:7b", "phi4:14b", "deepseek-r1:7b",
		),
	),
	TaskDefinition(
		id = "agent_skills",
		title = "Agent Skills",
		description = "Tool-augmented LLM — Wikipedia, maps, and modular skills",
		iconEmoji = "\uD83E\uDD16",
		iconGradient = TaskIconGradient.GREEN,
		modelCount = 6,
		category = TaskCategory.LLM,
		isFeatured = true,
		recommendedModels = listOf(
			"gemma3:4b", "gemma3:12b", "qwen2.5:7b",
			"mistral:7b", "phi4:14b", "llama3.2:8b",
		),
	),
	TaskDefinition(
		id = "ask_image",
		title = "Ask Image",
		description = "Identify, describe, and analyze images",
		iconEmoji = "\uD83D\uDDBC\uFE0F",
		iconGradient = TaskIconGradient.RED,
		modelCount = 4,
		category = TaskCategory.LLM,
		recommendedModels = listOf("gemma3:4b", "gemma3:12b", "llava:7b", "llava:13b"),
	),
	TaskDefinition(
		id = "audio_scribe",
		title = "Audio Scribe",
		description = "Transcribe and translate voice recordings",
		iconEmoji = "\uD83C\uDF99\uFE0F",
		iconGradient = TaskIconGradient.YELLOW,
		modelCount = 2,
		category = TaskCategory.LLM,
		recommendedModels = listOf("whisper:base", "whisper:small"),
	),
	TaskDefinition(
		id = "prompt_lab",
		title = "Prompt Lab",
		description = "Test prompts with granular parameter control",
		iconEmoji = "\uD83E\uDDEA",
		iconGradient = TaskIconGradient.BLUE,
		modelCount = 8,
		category = TaskCategory.LLM,
		recommendedModels = listOf(
			"gemma3:4b", "gemma3:12b", "llama3.2:3b", "llama3.2:8b",
			"qwen2.5:7b", "mistral:7b", "phi4:14b", "deepseek-r1:7b",
		),
	),
	TaskDefinition(
		id = "desktop_actions",
		title = "Desktop Actions",
		description = "Shell, files, apps & clipboard via natural language",
		iconEmoji = "\uD83D\uDDA5\uFE0F",
		iconGradient = TaskIconGradient.GREEN,
		modelCount = 2,
		category = TaskCategory.LLM,
		recommendedModels = listOf("gemma3:4b", "qwen2.5:7b"),
	),
	TaskDefinition(
		id = "tiny_garden",
		title = "Tiny Garden",
		description = "Grow a virtual garden with AI-powered interactions",
		iconEmoji = "\uD83C\uDF31",
		iconGradient = TaskIconGradient.GREEN,
		modelCount = 2,
		category = TaskCategory.EXPERIMENTAL,
		recommendedModels = listOf("gemma3:4b", "gemma3:12b"),
	),
	TaskDefinition(
		id = "phone_explorer",
		title = "Phone Explorer",
		description = "Dashboard, search, and chat with your phone data",
		iconEmoji = "\uD83D\uDCF1",
		iconGradient = TaskIconGradient.BLUE,
		modelCount = 1,
		category = TaskCategory.LLM,
		recommendedModels = listOf("gemma3:4b"),
	),
)
