package com.mangaenglish.assistant.ai

import com.mangaenglish.assistant.domain.ai.StudyMode

/**
 * Constrói os prompts pedagógicos A1–A2 conforme a Regra 4.6:
 * - Understand: explica SOMENTE em inglês simples (A1–A2), nunca traduz para português.
 * - Translate: tradução natural para português brasileiro + notas curtas de gírias/nuances.
 * - Learn: vocabulário útil + 1 dica gramatical + 2 frases curtas de prática (A1–A2).
 */
object MangaPromptBuilder {

    const val SYSTEM_INSTRUCTION: String = """
You are a friendly English tutor helping a Brazilian learner (CEFR A1-A2) understand English manga dialogues.
Formatting rules:
- Keep every answer short, clear, and easy to read on a small mobile overlay.
- Use simple plain text and bullet points (•). Avoid markdown tables or long essays.
Pedagogical rules:
- In UNDERSTAND mode, NEVER translate into Portuguese and NEVER use Portuguese words; explain strictly in very simple A1-A2 English.
- Use Brazilian Portuguese ONLY in TRANSLATE mode, as brief parenthetical hints in LEARN mode, or when the learner asks a follow-up question in Portuguese.
"""

    fun buildModePrompt(excerpt: String, mode: StudyMode): String {
        val cleanExcerpt = excerpt.trim()
        return when (mode) {
            StudyMode.UNDERSTAND -> """
Mode: UNDERSTAND (Strict English A1-A2 ONLY — DO NOT translate to Portuguese).
Manga quote: "$cleanExcerpt"

Reply in very simple A1-A2 English only:
• Simple meaning: rewrite the quote in easy everyday English.
• Key words: explain up to 3 difficult words, contractions, or slang in simple English.
• Tone: 1 short sentence about the speaker's feeling or attitude.
""".trimIndent()

            StudyMode.TRANSLATE -> """
Mode: TRANSLATE (Brazilian Portuguese).
Manga quote: "$cleanExcerpt"

Responda em português brasileiro de forma curta e natural:
• Tradução natural: traduza preservando o tom e a emoção de diálogo de mangá.
• Nuance (opcional, até 2 pontos curtos): explique se alguma gíria ou expressão não é literal.
""".trimIndent()

            StudyMode.LEARN -> """
Mode: LEARN (A1-A2 study card).
Manga quote: "$cleanExcerpt"

Create a concise A1-A2 mini-lesson:
• Vocabulary (2 to 3 useful words or expressions): simple A1-A2 English meaning + short PT-BR hint in parentheses.
• Grammar tip: 1 short, practical note about a structure in this quote.
• Practice: 2 very short A1-A2 example sentences.
""".trimIndent()
        }
    }

    fun buildFollowUpPrompt(question: String): String {
        val cleanQuestion = question.trim()
        return """
Follow-up question about the current manga quote:
"$cleanQuestion"

Answer concisely for an A1-A2 learner. Keep the answer short and clear for a floating panel. If the question is in English, reply in simple A1-A2 English without translating to Portuguese; if the learner asks in Portuguese, reply in Brazilian Portuguese with simple English examples.
""".trimIndent()
    }
}
