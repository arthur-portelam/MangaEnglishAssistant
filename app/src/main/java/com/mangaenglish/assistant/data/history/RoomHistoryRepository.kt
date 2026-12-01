package com.mangaenglish.assistant.data.history

import com.mangaenglish.assistant.data.local.dao.HistoryDao
import com.mangaenglish.assistant.data.local.entity.HistoryEntity
import com.mangaenglish.assistant.domain.ai.StudyMode
import com.mangaenglish.assistant.domain.history.HistoryItem
import com.mangaenglish.assistant.domain.history.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomHistoryRepository(
    private val historyDao: HistoryDao,
) : HistoryRepository {

    override fun observeHistory(): Flow<List<HistoryItem>> =
        historyDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun saveHistory(
        excerpt: String,
        studyMode: StudyMode,
        aiResponse: String,
    ) {
        val cleanExcerpt = excerpt.trim()
        val cleanResponse = aiResponse.trim()
        if (cleanExcerpt.isEmpty() || cleanResponse.isEmpty()) return

        historyDao.insert(
            HistoryEntity(
                excerpt = cleanExcerpt,
                studyMode = studyMode.name,
                aiResponse = cleanResponse,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun deleteById(id: Long) {
        historyDao.deleteById(id)
    }

    override suspend fun clearAll() {
        historyDao.clearAll()
    }

    private fun HistoryEntity.toDomain(): HistoryItem {
        val parsedMode = runCatching { StudyMode.valueOf(studyMode) }
            .getOrDefault(StudyMode.UNDERSTAND)
        return HistoryItem(
            id = id,
            excerpt = excerpt,
            studyMode = parsedMode,
            aiResponse = aiResponse,
            createdAtMillis = createdAtMillis,
        )
    }
}
