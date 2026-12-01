package com.mangaenglish.assistant.domain.ai

/**
 * Contrato da camada de domínio para análise pedagógica de trechos de mangá
 * e chat contextual em memória (Sprint 04).
 */
interface MangaAiTutor {
    suspend fun analyzeExcerpt(excerpt: String, mode: StudyMode): Result<List<AiChatMessage>>
    suspend fun sendFollowUp(question: String): Result<List<AiChatMessage>>
    fun currentMessages(): List<AiChatMessage>
    fun resetSession()
}
