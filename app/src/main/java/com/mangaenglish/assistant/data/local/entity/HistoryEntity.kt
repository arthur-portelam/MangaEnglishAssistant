package com.mangaenglish.assistant.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val excerpt: String,
    val studyMode: String,
    val aiResponse: String,
    val createdAtMillis: Long,
)
