package com.mangaenglish.assistant.domain.vocabulary

import kotlinx.coroutines.flow.Flow

interface VocabularyRepository {
    fun observeVocabulary(): Flow<List<VocabularyItem>>
    suspend fun saveVocabulary(expression: String, meaning: String, contextExcerpt: String)
    suspend fun recordReview(id: Long, isMastered: Boolean)
    suspend fun setMastered(id: Long, isMastered: Boolean)
    suspend fun deleteById(id: Long)
}
