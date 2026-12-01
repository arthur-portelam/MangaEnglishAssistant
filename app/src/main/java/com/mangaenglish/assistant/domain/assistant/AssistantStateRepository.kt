package com.mangaenglish.assistant.domain.assistant

import kotlinx.coroutines.flow.StateFlow

interface AssistantStateRepository {
    val state: StateFlow<AssistantState>

    fun setRunning(isRunning: Boolean)
    fun setExpanded(isExpanded: Boolean)
    fun reportError(message: String)
    fun clearError()
}
