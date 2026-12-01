package com.mangaenglish.assistant.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vocabulary")
data class VocabularyEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val expression: String,
    val meaning: String,
    val contextExcerpt: String,
    val isMastered: Boolean = false,
    val reviewCount: Int = 0,
    val createdAtMillis: Long,
)
