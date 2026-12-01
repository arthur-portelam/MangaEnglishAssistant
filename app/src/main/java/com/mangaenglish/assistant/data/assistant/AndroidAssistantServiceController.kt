package com.mangaenglish.assistant.data.assistant

import android.content.Context
import androidx.core.content.ContextCompat
import com.mangaenglish.assistant.domain.assistant.AssistantServiceController
import com.mangaenglish.assistant.service.FloatingAssistantService

class AndroidAssistantServiceController(
    context: Context,
) : AssistantServiceController {

    private val appContext: Context = context.applicationContext

    override fun startAssistant() {
        val intent = FloatingAssistantService.createStartIntent(appContext)
        ContextCompat.startForegroundService(appContext, intent)
    }

    override fun stopAssistant() {
        val intent = FloatingAssistantService.createStopIntent(appContext)
        appContext.stopService(intent)
    }
}
