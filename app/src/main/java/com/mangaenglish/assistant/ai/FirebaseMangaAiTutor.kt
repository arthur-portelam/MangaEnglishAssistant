package com.mangaenglish.assistant.ai

import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.Chat
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.mangaenglish.assistant.domain.ai.AiChatMessage
import com.mangaenglish.assistant.domain.ai.MangaAiTutor
import com.mangaenglish.assistant.domain.ai.StudyMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

/**
 * Implementação do tutor pedagógico usando Firebase AI Logic (Gemini Developer API).
 * Prioriza [PRIMARY_MODEL_NAME] (baixa latência) com timeout explícito e fallback automático
 * para [FALLBACK_MODEL_NAME], preservando o histórico do chat em memória.
 */
class FirebaseMangaAiTutor : MangaAiTutor {

    private val mutex = Mutex()

    private val primaryModel: GenerativeModel by lazy { createModel(PRIMARY_MODEL_NAME) }
    private val fallbackModel: GenerativeModel by lazy { createModel(FALLBACK_MODEL_NAME) }

    private var activeExcerpt: String? = null
    private var activeChat: Chat? = null
    private var usingFallbackModel: Boolean = false
    private val messages = mutableListOf<AiChatMessage>()

    override suspend fun analyzeExcerpt(
        excerpt: String,
        mode: StudyMode,
    ): Result<List<AiChatMessage>> = mutex.withLock {
        val cleanExcerpt = excerpt.trim()
        if (cleanExcerpt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Capture ou digite um trecho antes de enviar para a IA."))
        }

        if (activeExcerpt != cleanExcerpt || activeChat == null) {
            activeExcerpt = cleanExcerpt
            usingFallbackModel = false
            activeChat = primaryModel.startChat()
            messages.clear()
        }

        val prompt = MangaPromptBuilder.buildModePrompt(cleanExcerpt, mode)
        return sendWithResilience(
            prompt = prompt,
            userDisplayMessage = null,
            assistantBadge = mode.label,
        )
    }

    override suspend fun sendFollowUp(question: String): Result<List<AiChatMessage>> = mutex.withLock {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) {
            return Result.failure(IllegalArgumentException("Digite uma pergunta para continuar o chat."))
        }

        if (activeChat == null) {
            return Result.failure(
                IllegalStateException("Escolha primeiro Understand, Translate ou Learn para iniciar o contexto."),
            )
        }

        val prompt = MangaPromptBuilder.buildFollowUpPrompt(cleanQuestion)
        return sendWithResilience(
            prompt = prompt,
            userDisplayMessage = cleanQuestion,
            assistantBadge = CHAT_BADGE,
        )
    }

    override fun currentMessages(): List<AiChatMessage> = messages.toList()

    override fun resetSession() {
        activeExcerpt = null
        activeChat = null
        usingFallbackModel = false
        messages.clear()
    }

    private suspend fun sendWithResilience(
        prompt: String,
        userDisplayMessage: String?,
        assistantBadge: String,
    ): Result<List<AiChatMessage>> {
        val initialChat = requireNotNull(activeChat)
        val historyBeforeTurn: List<Content> = initialChat.history.toList()
        val currentModelLabel = if (usingFallbackModel) FALLBACK_MODEL_NAME else PRIMARY_MODEL_NAME

        return try {
            val responseText = executeSend(
                chat = initialChat,
                prompt = prompt,
                modelLabel = currentModelLabel,
                timeoutMs = PRIMARY_TIMEOUT_MS,
            )
            recordSuccessfulTurn(userDisplayMessage, responseText, assistantBadge)
        } catch (primaryError: Throwable) {
            if (primaryError is CancellationException && primaryError !is TimeoutCancellationException) {
                throw primaryError
            }

            if (!shouldTryFallback(primaryError)) {
                Log.e(TAG, "Erro na chamada do Firebase AI Logic ($currentModelLabel)", primaryError)
                return Result.failure(IllegalStateException(mapFriendlyError(primaryError), primaryError))
            }

            val alternateModelName = if (usingFallbackModel) PRIMARY_MODEL_NAME else FALLBACK_MODEL_NAME
            val alternateModel = if (usingFallbackModel) primaryModel else fallbackModel
            Log.w(
                TAG,
                "Falha/lentidão em $currentModelLabel (${primaryError.javaClass.simpleName}); tentando $alternateModelName.",
                primaryError,
            )

            try {
                usingFallbackModel = !usingFallbackModel
                val retryChat = alternateModel.startChat(history = historyBeforeTurn).also {
                    activeChat = it
                }
                val responseText = executeSend(
                    chat = retryChat,
                    prompt = prompt,
                    modelLabel = alternateModelName,
                    timeoutMs = FALLBACK_TIMEOUT_MS,
                )
                recordSuccessfulTurn(userDisplayMessage, responseText, assistantBadge)
            } catch (fallbackError: Throwable) {
                if (fallbackError is CancellationException && fallbackError !is TimeoutCancellationException) {
                    throw fallbackError
                }
                Log.e(TAG, "Erro também no fallback ($alternateModelName)", fallbackError)
                Result.failure(IllegalStateException(mapFriendlyError(fallbackError), fallbackError))
            }
        }
    }

    private suspend fun executeSend(
        chat: Chat,
        prompt: String,
        modelLabel: String,
        timeoutMs: Long,
    ): String {
        val startMs = SystemClock.elapsedRealtime()
        val text = withTimeout(timeoutMs) {
            withContext(Dispatchers.IO) {
                chat.sendMessage(prompt).text?.trim()
            }
        }
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        Log.i(TAG, "Resposta recebida via $modelLabel em ${elapsedMs}ms")

        if (text.isNullOrEmpty()) {
            throw IllegalStateException("A IA retornou uma resposta vazia. Tente novamente.")
        }
        return text
    }

    private fun recordSuccessfulTurn(
        userDisplayMessage: String?,
        responseText: String,
        assistantBadge: String,
    ): Result<List<AiChatMessage>> {
        if (userDisplayMessage != null) {
            appendBounded(
                AiChatMessage(
                    sender = AiChatMessage.Sender.USER,
                    text = userDisplayMessage,
                ),
            )
        }

        appendBounded(
            AiChatMessage(
                sender = AiChatMessage.Sender.ASSISTANT,
                text = responseText,
                badge = assistantBadge,
            ),
        )

        return Result.success(messages.toList())
    }

    private fun createModel(modelName: String): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.35f
                maxOutputTokens = MAX_OUTPUT_TOKENS
            },
            systemInstruction = content {
                text(MangaPromptBuilder.SYSTEM_INSTRUCTION.trim())
            },
        )

    private fun appendBounded(message: AiChatMessage) {
        messages.add(message)
        while (messages.size > MAX_IN_MEMORY_MESSAGES) {
            messages.removeAt(0)
        }
    }

    private fun shouldTryFallback(error: Throwable): Boolean {
        if (error is TimeoutCancellationException) return true
        val raw = error.message.orEmpty()
        return isHighDemandError(error) ||
            raw.contains("not found", ignoreCase = true) ||
            raw.contains("no longer available", ignoreCase = true)
    }

    private fun isHighDemandError(error: Throwable): Boolean {
        val raw = error.message.orEmpty()
        return raw.contains("high demand", ignoreCase = true) ||
            raw.contains("overloaded", ignoreCase = true) ||
            raw.contains("503") ||
            raw.contains("UNAVAILABLE", ignoreCase = true)
    }

    private fun mapFriendlyError(error: Throwable): String {
        val raw = error.message.orEmpty().trim()
        return when {
            error is TimeoutCancellationException ->
                "A consulta demorou demais (tempo esgotado). Verifique sua conexão e tente novamente."

            error is IOException || raw.contains("Unable to resolve host", ignoreCase = true) ->
                "Sem conexão com a internet. Verifique o Wi-Fi ou dados móveis e tente novamente."

            isHighDemandError(error) ->
                "Servidor da IA com alta demanda no momento. Aguarde alguns segundos e tente novamente."

            raw.contains("quota", ignoreCase = true) || raw.contains("429") ->
                "Limite temporário da API atingido. Aguarde alguns segundos e tente novamente."

            raw.contains("API has not been used", ignoreCase = true) ||
                raw.contains("not enabled", ignoreCase = true) ->
                "Ative o Firebase AI Logic (Gemini Developer API) no Firebase Console e aguarde 1 minuto."

            raw.contains("App Check", ignoreCase = true) ||
                raw.contains("attestation", ignoreCase = true) ->
                "Falha de validação do Firebase App Check. Registre o Debug Token no Console se o Enforcement estiver ativo."

            raw.isNotEmpty() ->
                "Erro da IA (${error.javaClass.simpleName}): ${raw.take(180)}"

            else -> "Não foi possível obter resposta da IA (${error.javaClass.simpleName}). Tente novamente."
        }
    }

    companion object {
        private const val TAG = "MangaAiTutor"
        private const val PRIMARY_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val FALLBACK_MODEL_NAME = "gemini-3.8-flash"
        private const val PRIMARY_TIMEOUT_MS = 12_000L
        private const val FALLBACK_TIMEOUT_MS = 15_000L
        private const val MAX_OUTPUT_TOKENS = 600
        private const val MAX_IN_MEMORY_MESSAGES = 12
        private const val CHAT_BADGE = "Chat"
    }
}
