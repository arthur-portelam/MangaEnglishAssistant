package com.mangaenglish.assistant.domain.history

import com.mangaenglish.assistant.domain.ai.StudyMode
import kotlinx.coroutines.flow.Flow

interface HistoryRepository {
    fun observeHistory(): Flow<List<HistoryItem>>
    suspend fun saveHistory(excerpt: String, studyMode: StudyMode, aiResponse: String)
    suspend fun deleteById(id: Long)
    suspend fun clearAll()
}
