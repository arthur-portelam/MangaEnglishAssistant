package com.mangaenglish.assistant.domain.assistant

data class AssistantState(
    val isRunning: Boolean = false,
    val isExpanded: Boolean = false,
    val errorMessage: String? = null,
)
