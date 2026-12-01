package com.mangaenglish.assistant

import android.app.Application
import android.content.ComponentCallbacks2
import android.util.Log
import com.mangaenglish.assistant.ai.AppCheckInstaller

/**
 * Ponto de entrada da aplicação que inicializa o [AppContainer] manual,
 * o Firebase e o Firebase App Check (Debug em debug / Play Integrity em release).
 * Não expõe referências estáticas de Context para evitar memory leaks.
 */
class MangaEnglishApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        runCatching { AppCheckInstaller.install(this) }
        container = DefaultAppContainer(this)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::container.isInitialized) return
        val isServiceRunning = container.assistantStateRepository.state.value.isRunning
        if (!isServiceRunning && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            container.mangaAiTutor.resetSession()
            Log.i(TAG, "App em segundo plano (trim=$level): sessão em memória da IA limpa.")
        }
    }

    companion object {
        private const val TAG = "MangaEnglishApp"
    }
}
