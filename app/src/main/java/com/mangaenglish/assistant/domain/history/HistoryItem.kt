package com.mangaenglish.assistant.domain.history

import com.mangaenglish.assistant.domain.ai.StudyMode

data class HistoryItem(
    val id: Long = 0L,
    val excerpt: String,
    val studyMode: StudyMode,
    val aiResponse: String,
    val createdAtMillis: Long,
)
