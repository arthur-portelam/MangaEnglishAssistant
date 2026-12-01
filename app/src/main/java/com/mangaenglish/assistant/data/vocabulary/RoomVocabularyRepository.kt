package com.mangaenglish.assistant.data.vocabulary

import com.mangaenglish.assistant.data.local.dao.VocabularyDao
import com.mangaenglish.assistant.data.local.entity.VocabularyEntity
import com.mangaenglish.assistant.domain.vocabulary.VocabularyItem
import com.mangaenglish.assistant.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomVocabularyRepository(
    private val vocabularyDao: VocabularyDao,
) : VocabularyRepository {

    override fun observeVocabulary(): Flow<List<VocabularyItem>> =
        vocabularyDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun saveVocabulary(
        expression: String,
        meaning: String,
        contextExcerpt: String,
    ) {
        val cleanExpression = expression.trim()
        val cleanMeaning = meaning.trim()
        if (cleanExpression.isEmpty() || cleanMeaning.isEmpty()) return

        vocabularyDao.insert(
            VocabularyEntity(
                expression = cleanExpression,
                meaning = cleanMeaning,
                contextExcerpt = contextExcerpt.trim(),
                isMastered = false,
                reviewCount = 0,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun recordReview(id: Long, isMastered: Boolean) {
        vocabularyDao.recordReview(id = id, isMastered = isMastered)
    }

    override suspend fun setMastered(id: Long, isMastered: Boolean) {
        vocabularyDao.setMastered(id = id, isMastered = isMastered)
    }

    override suspend fun deleteById(id: Long) {
        vocabularyDao.deleteById(id)
    }

    private fun VocabularyEntity.toDomain(): VocabularyItem =
        VocabularyItem(
            id = id,
            expression = expression,
            meaning = meaning,
            contextExcerpt = contextExcerpt,
            isMastered = isMastered,
            reviewCount = reviewCount,
            createdAtMillis = createdAtMillis,
        )
}
