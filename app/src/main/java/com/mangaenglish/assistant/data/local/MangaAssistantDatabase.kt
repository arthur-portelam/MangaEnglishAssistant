package com.mangaenglish.assistant.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.mangaenglish.assistant.data.local.dao.HistoryDao
import com.mangaenglish.assistant.data.local.dao.VocabularyDao
import com.mangaenglish.assistant.data.local.entity.HistoryEntity
import com.mangaenglish.assistant.data.local.entity.VocabularyEntity

@Database(
    entities = [
        HistoryEntity::class,
        VocabularyEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MangaAssistantDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun vocabularyDao(): VocabularyDao

    companion object {
        const val DATABASE_NAME = "manga_english_assistant.db"
    }
}
