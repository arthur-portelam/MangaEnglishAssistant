package com.mangaenglish.assistant

import android.content.Context
import androidx.room.Room
import com.mangaenglish.assistant.ai.FirebaseMangaAiTutor
import com.mangaenglish.assistant.data.assistant.AndroidAssistantServiceController
import com.mangaenglish.assistant.data.assistant.InMemoryAssistantStateRepository
import com.mangaenglish.assistant.data.history.RoomHistoryRepository
import com.mangaenglish.assistant.data.local.MangaAssistantDatabase
import com.mangaenglish.assistant.data.permission.AndroidOverlayPermissionChecker
import com.mangaenglish.assistant.data.vocabulary.RoomVocabularyRepository
import com.mangaenglish.assistant.domain.ai.MangaAiTutor
import com.mangaenglish.assistant.domain.assistant.AssistantServiceController
import com.mangaenglish.assistant.domain.assistant.AssistantStateRepository
import com.mangaenglish.assistant.domain.history.HistoryRepository
import com.mangaenglish.assistant.domain.permission.OverlayPermissionChecker
import com.mangaenglish.assistant.domain.vocabulary.VocabularyRepository

/**
 * Container de injeção de dependência manual para manter o APK leve
 * e reduzir o tempo de inicialização em dispositivos com 2 GB de RAM.
 */
interface AppContainer {
    val overlayPermissionChecker: OverlayPermissionChecker
    val assistantStateRepository: AssistantStateRepository
    val assistantServiceController: AssistantServiceController
    val mangaAiTutor: MangaAiTutor
    val historyRepository: HistoryRepository
    val vocabularyRepository: VocabularyRepository
}

class DefaultAppContainer(
    context: Context,
) : AppContainer {

    private val appContext: Context = context.applicationContext

    private val database: MangaAssistantDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            MangaAssistantDatabase::class.java,
            MangaAssistantDatabase.DATABASE_NAME,
        ).build()
    }

    override val overlayPermissionChecker: OverlayPermissionChecker by lazy {
        AndroidOverlayPermissionChecker(appContext)
    }

    override val assistantStateRepository: AssistantStateRepository by lazy {
        InMemoryAssistantStateRepository()
    }

    override val assistantServiceController: AssistantServiceController by lazy {
        AndroidAssistantServiceController(appContext)
    }

    override val mangaAiTutor: MangaAiTutor by lazy {
        FirebaseMangaAiTutor()
    }

    override val historyRepository: HistoryRepository by lazy {
        RoomHistoryRepository(database.historyDao())
    }

    override val vocabularyRepository: VocabularyRepository by lazy {
        RoomVocabularyRepository(database.vocabularyDao())
    }
}
