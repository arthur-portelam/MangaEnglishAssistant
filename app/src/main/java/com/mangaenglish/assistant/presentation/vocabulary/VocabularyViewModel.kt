package com.mangaenglish.assistant.presentation.vocabulary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mangaenglish.assistant.AppContainer
import com.mangaenglish.assistant.domain.vocabulary.VocabularyItem
import com.mangaenglish.assistant.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VocabularyFilter(val label: String) {
    TO_REVIEW("Para revisar"),
    MASTERED("Dominados"),
    ALL("Todos"),
}

data class VocabularyUiState(
    val allItems: List<VocabularyItem> = emptyList(),
    val filter: VocabularyFilter = VocabularyFilter.TO_REVIEW,
    val isReviewMode: Boolean = false,
    val reviewIndex: Int = 0,
    val isAnswerVisible: Boolean = false,
    val isLoading: Boolean = true,
) {
    val toReviewItems: List<VocabularyItem>
        get() = allItems.filter { !it.isMastered }

    val masteredCount: Int
        get() = allItems.count { it.isMastered }

    val visibleItems: List<VocabularyItem>
        get() = when (filter) {
            VocabularyFilter.TO_REVIEW -> toReviewItems
            VocabularyFilter.MASTERED -> allItems.filter { it.isMastered }
            VocabularyFilter.ALL -> allItems
        }

    val currentReviewItem: VocabularyItem?
        get() {
            val queue = toReviewItems
            if (queue.isEmpty()) return null
            return queue[reviewIndex.coerceIn(0, queue.lastIndex)]
        }
}

private data class VocabularyControlsState(
    val filter: VocabularyFilter = VocabularyFilter.TO_REVIEW,
    val isReviewMode: Boolean = false,
    val reviewIndex: Int = 0,
    val isAnswerVisible: Boolean = false,
)

class VocabularyViewModel(
    private val vocabularyRepository: VocabularyRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(VocabularyControlsState())

    val uiState: StateFlow<VocabularyUiState> = combine(
        vocabularyRepository.observeVocabulary(),
        controls,
    ) { items, ctrl ->
        val pendingSize = items.count { !it.isMastered }
        val safeIndex = if (pendingSize == 0) 0 else ctrl.reviewIndex.coerceIn(0, pendingSize - 1)
        VocabularyUiState(
            allItems = items,
            filter = ctrl.filter,
            isReviewMode = ctrl.isReviewMode,
            reviewIndex = safeIndex,
            isAnswerVisible = ctrl.isAnswerVisible,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VocabularyUiState(),
    )

    fun setFilter(filter: VocabularyFilter) {
        controls.update { it.copy(filter = filter, isReviewMode = false) }
    }

    fun setReviewMode(enabled: Boolean) {
        controls.update {
            it.copy(
                isReviewMode = enabled,
                reviewIndex = 0,
                isAnswerVisible = false,
            )
        }
    }

    fun revealReviewAnswer() {
        controls.update { it.copy(isAnswerVisible = true) }
    }

    fun markReviewAgain(item: VocabularyItem) {
        val pendingCount = uiState.value.toReviewItems.size
        viewModelScope.launch {
            vocabularyRepository.recordReview(id = item.id, isMastered = false)
        }
        controls.update { current ->
            val nextIndex = if (pendingCount > 1) (current.reviewIndex + 1) % pendingCount else 0
            current.copy(reviewIndex = nextIndex, isAnswerVisible = false)
        }
    }

    fun markReviewMastered(item: VocabularyItem) {
        viewModelScope.launch {
            vocabularyRepository.recordReview(id = item.id, isMastered = true)
        }
        controls.update { it.copy(isAnswerVisible = false) }
    }

    fun addManualWord(expression: String, meaning: String, contextExcerpt: String) {
        viewModelScope.launch {
            vocabularyRepository.saveVocabulary(
                expression = expression,
                meaning = meaning,
                contextExcerpt = contextExcerpt,
            )
        }
    }

    fun toggleMastered(item: VocabularyItem) {
        viewModelScope.launch {
            vocabularyRepository.setMastered(id = item.id, isMastered = !item.isMastered)
        }
    }

    fun deleteItem(id: Long) {
        viewModelScope.launch {
            vocabularyRepository.deleteById(id)
        }
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(VocabularyViewModel::class.java)) {
                        return VocabularyViewModel(container.vocabularyRepository) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
