package com.mangaenglish.assistant.data.assistant

import com.mangaenglish.assistant.domain.assistant.AssistantState
import com.mangaenglish.assistant.domain.assistant.AssistantStateRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Estado em memória do serviço flutuante, compartilhado via [com.mangaenglish.assistant.AppContainer]
 * sem depender de referências estáticas de Service ou Context.
 */
class InMemoryAssistantStateRepository : AssistantStateRepository {

    private val _state = MutableStateFlow(AssistantState())
    override val state: StateFlow<AssistantState> = _state.asStateFlow()

    override fun setRunning(isRunning: Boolean) {
        _state.update { current ->
            current.copy(
                isRunning = isRunning,
                isExpanded = if (isRunning) current.isExpanded else false,
                errorMessage = if (isRunning) null else current.errorMessage,
            )
        }
    }

    override fun setExpanded(isExpanded: Boolean) {
        _state.update { current ->
            current.copy(isExpanded = current.isRunning && isExpanded)
        }
    }

    override fun reportError(message: String) {
        _state.update {
            it.copy(
                isRunning = false,
                isExpanded = false,
                errorMessage = message,
            )
        }
    }

    override fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}
