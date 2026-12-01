package com.mangaenglish.assistant.domain.ai

data class AiChatMessage(
    val sender: Sender,
    val text: String,
    val badge: String? = null,
) {
    enum class Sender {
        USER,
        ASSISTANT,
    }
}
