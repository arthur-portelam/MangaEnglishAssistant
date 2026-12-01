package com.mangaenglish.assistant.ai

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize

/**
 * Variante DEBUG: instala o DebugAppCheckProviderFactory para testes locais no Moto E20.
 * Nunca é incluído no APK de release.
 */
object AppCheckInstaller {

    fun install(context: Context) {
        Firebase.initialize(context = context)
        Firebase.appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance(),
        )
    }
}
