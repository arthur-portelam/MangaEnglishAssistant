package com.mangaenglish.assistant.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mangaenglish.assistant.MangaEnglishApp
import com.mangaenglish.assistant.presentation.theme.MangaEnglishAssistantTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as MangaEnglishApp).container

        setContent {
            MangaEnglishAssistantTheme {
                MainAppScreen(appContainer = appContainer)
            }
        }
    }
}
