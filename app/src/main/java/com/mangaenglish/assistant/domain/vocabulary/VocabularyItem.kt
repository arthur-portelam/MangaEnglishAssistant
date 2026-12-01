package com.mangaenglish.assistant.domain.vocabulary

data class VocabularyItem(
    val id: Long = 0L,
    val expression: String,
    val meaning: String,
    val contextExcerpt: String,
    val isMastered: Boolean = false,
    val reviewCount: Int = 0,
    val createdAtMillis: Long,
)
