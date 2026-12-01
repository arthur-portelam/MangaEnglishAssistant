package com.mangaenglish.assistant.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mangaenglish.assistant.AppContainer
import com.mangaenglish.assistant.domain.history.HistoryItem
import com.mangaenglish.assistant.domain.history.HistoryRepository
import com.mangaenglish.assistant.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val items: List<HistoryItem> = emptyList(),
    val isLoading: Boolean = true,
)

class HistoryViewModel(
    private val historyRepository: HistoryRepository,
    private val vocabularyRepository: VocabularyRepository,
) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = historyRepository
        .observeHistory()
        .map { items -> HistoryUiState(items = items, isLoading = false) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HistoryUiState(),
        )

    fun saveToVocabulary(item: HistoryItem) {
        viewModelScope.launch {
            vocabularyRepository.saveVocabulary(
                expression = item.excerpt,
                meaning = item.aiResponse,
                contextExcerpt = item.excerpt,
            )
        }
    }

    fun deleteItem(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteById(id)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(HistoryViewModel::class.java)) {
                        return HistoryViewModel(
                            historyRepository = container.historyRepository,
                            vocabularyRepository = container.vocabularyRepository,
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
