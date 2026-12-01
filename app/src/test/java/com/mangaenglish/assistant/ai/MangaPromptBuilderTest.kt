package com.mangaenglish.assistant.ai

import com.mangaenglish.assistant.domain.ai.StudyMode
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPromptBuilderTest {

    @Test
    fun understandPrompt_enforcesEnglishOnlyAndForbidsPortugueseTranslation() {
        val prompt = MangaPromptBuilder.buildModePrompt("You've gotta be kidding me!", StudyMode.UNDERSTAND)

        assertTrue(prompt.contains("DO NOT translate to Portuguese"))
        assertTrue(prompt.contains("A1-A2"))
        assertTrue(prompt.contains("You've gotta be kidding me!"))
    }

    @Test
    fun translatePrompt_requestsNaturalBrazilianPortuguese() {
        val prompt = MangaPromptBuilder.buildModePrompt("Don't mess with me!", StudyMode.TRANSLATE)

        assertTrue(prompt.contains("português brasileiro"))
        assertTrue(prompt.contains("Don't mess with me!"))
    }

    @Test
    fun learnPrompt_requestsVocabularyGrammarAndPractice() {
        val prompt = MangaPromptBuilder.buildModePrompt("I won't give up.", StudyMode.LEARN)

        assertTrue(prompt.contains("Vocabulary"))
        assertTrue(prompt.contains("Grammar tip"))
        assertTrue(prompt.contains("Practice"))
    }
}
