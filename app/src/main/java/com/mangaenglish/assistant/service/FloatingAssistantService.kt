package com.mangaenglish.assistant.service

import android.app.Activity
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import com.mangaenglish.assistant.AppContainer
import com.mangaenglish.assistant.MangaEnglishApp
import com.mangaenglish.assistant.R
import com.mangaenglish.assistant.domain.ai.AiChatMessage
import com.mangaenglish.assistant.domain.ai.StudyMode
import com.mangaenglish.assistant.ocr.MlKitOcrEngine
import com.mangaenglish.assistant.presentation.capture.ScreenCapturePermissionActivity
import com.mangaenglish.assistant.service.capture.ScreenCapturer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ForegroundService responsável pela bolha flutuante, seleção de região,
 * captura via [MediaProjection] + [android.media.ImageReader], OCR com ML Kit
 * e atendimento pedagógico via Firebase AI Logic com chat contextual em memória.
 */
class FloatingAssistantService : Service() {

    private lateinit var appContainer: AppContainer
    private lateinit var notificationHelper: AssistantNotificationHelper
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var overlayController: OverlayWindowController? = null
    private var mediaProjection: MediaProjection? = null
    private var screenCapturer: ScreenCapturer? = null
    private var ocrEngine: MlKitOcrEngine? = null
    private var activeCaptureJob: Job? = null
    private var activeAiJob: Job? = null

    private val mediaProjectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post {
                releaseMediaProjection(stopProjection = false)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        appContainer = (application as MangaEnglishApp).container
        notificationHelper = AssistantNotificationHelper(this).apply {
            ensureChannel()
        }
        overlayController = OverlayWindowController(
            serviceContext = this,
            onExpandedChanged = { expanded ->
                appContainer.assistantStateRepository.setExpanded(expanded)
            },
            onCaptureRequested = {
                handleCaptureRequested()
            },
            onStudyModeRequested = { excerpt, mode ->
                handleStudyModeRequested(excerpt, mode)
            },
            onFollowUpRequested = { question ->
                handleFollowUpRequested(question)
            },
            onSaveVocabularyRequested = { excerpt, explanation ->
                handleSaveVocabularyRequested(excerpt, explanation)
            },
            onClearSessionRequested = {
                activeAiJob?.cancel()
                appContainer.mangaAiTutor.resetSession()
            },
            onStopRequested = {
                stopAssistantAndSelf()
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAssistantAndSelf()
                return START_NOT_STICKY
            }

            ACTION_CAPTURE_DENIED -> {
                if (appContainer.assistantStateRepository.state.value.isRunning) {
                    overlayController?.showPanel(
                        isLoading = false,
                        feedbackMessage = "Permissão de captura cancelada.",
                    )
                }
                return START_NOT_STICKY
            }

            ACTION_CAPTURE_GRANTED -> {
                handleCapturePermissionGranted(intent)
                return START_NOT_STICKY
            }
        }

        startInForeground(includeMediaProjection = false)

        if (!appContainer.overlayPermissionChecker.canDrawOverlays()) {
            appContainer.assistantStateRepository.reportError(
                "Permissão de sobreposição não concedida. Libere a permissão antes de iniciar.",
            )
            stopAssistantAndSelf()
            return START_NOT_STICKY
        }

        val attachResult = runCatching {
            overlayController?.showBubble()
        }

        if (attachResult.isFailure) {
            val reason = attachResult.exceptionOrNull()?.javaClass?.simpleName ?: "Erro desconhecido"
            appContainer.assistantStateRepository.reportError(
                "Não foi possível exibir a bolha flutuante ($reason). Verifique a permissão de sobreposição.",
            )
            stopAssistantAndSelf()
            return START_NOT_STICKY
        }

        appContainer.assistantStateRepository.setRunning(true)
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.onConfigurationChanged()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val isBusy = activeCaptureJob?.isActive == true || activeAiJob?.isActive == true
        if (!isBusy && level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            releaseOcrEngine("onTrimMemory($level)")
        }
        val isPanelExpanded = appContainer.assistantStateRepository.state.value.isExpanded
        if (!isBusy && !isPanelExpanded && level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            appContainer.mangaAiTutor.resetSession()
            Log.i(TAG, "Memória crítica ($level): histórico em memória da IA liberado.")
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (activeCaptureJob?.isActive != true) {
            releaseOcrEngine("onLowMemory")
        }
    }

    override fun onDestroy() {
        activeAiJob?.cancel()
        activeAiJob = null
        activeCaptureJob?.cancel()
        activeCaptureJob = null
        serviceScope.cancel()

        appContainer.mangaAiTutor.resetSession()
        releaseMediaProjection(stopProjection = true)
        ocrEngine?.close()
        ocrEngine = null
        screenCapturer = null

        overlayController?.detachAll()
        overlayController = null
        appContainer.assistantStateRepository.setRunning(false)
        super.onDestroy()
    }

    private fun handleCaptureRequested() {
        activeAiJob?.cancel()
        val canReuseSessionProjection =
            mediaProjection != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        if (canReuseSessionProjection) {
            openRegionSelector()
        } else {
            overlayController?.hideAllTemporarily()
            startActivity(ScreenCapturePermissionActivity.createIntent(this))
        }
    }

    private fun handleStudyModeRequested(excerpt: String, mode: StudyMode) {
        activeAiJob?.cancel()
        activeAiJob = serviceScope.launch {
            overlayController?.showPanel(
                isLoading = true,
                loadingMessage = getString(R.string.overlay_panel_loading_ai),
                feedbackMessage = null,
            )

            val result = appContainer.mangaAiTutor.analyzeExcerpt(excerpt, mode)
            result.onSuccess { messages ->
                val latestReply = messages
                    .lastOrNull { it.sender == AiChatMessage.Sender.ASSISTANT }
                    ?.text
                    .orEmpty()
                if (latestReply.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            appContainer.historyRepository.saveHistory(
                                excerpt = excerpt,
                                studyMode = mode,
                                aiResponse = latestReply,
                            )
                        }
                    }
                }
                overlayController?.showPanel(
                    isLoading = false,
                    extractedText = excerpt,
                    chatMessages = messages,
                    feedbackMessage = null,
                )
            }.onFailure { error ->
                overlayController?.showPanel(
                    isLoading = false,
                    feedbackMessage = error.message ?: "Não foi possível consultar a IA.",
                )
            }
        }
    }

    private fun handleSaveVocabularyRequested(excerpt: String, explanation: String) {
        serviceScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    appContainer.vocabularyRepository.saveVocabulary(
                        expression = excerpt,
                        meaning = explanation,
                        contextExcerpt = excerpt,
                    )
                }
            }
            val message = if (saved.isSuccess) {
                getString(R.string.overlay_vocabulary_saved_feedback)
            } else {
                "Não foi possível salvar no Vocabulário."
            }
            overlayController?.showPanel(
                isLoading = false,
                feedbackMessage = message,
            )
        }
    }

    private fun handleFollowUpRequested(question: String) {
        activeAiJob?.cancel()
        activeAiJob = serviceScope.launch {
            overlayController?.showPanel(
                isLoading = true,
                loadingMessage = getString(R.string.overlay_panel_loading_ai),
                feedbackMessage = null,
                clearFollowUpInput = true,
            )

            val result = appContainer.mangaAiTutor.sendFollowUp(question)
            result.onSuccess { messages ->
                overlayController?.showPanel(
                    isLoading = false,
                    chatMessages = messages,
                    feedbackMessage = null,
                )
            }.onFailure { error ->
                overlayController?.showPanel(
                    isLoading = false,
                    feedbackMessage = error.message ?: "Não foi possível enviar a pergunta.",
                )
            }
        }
    }

    private fun handleCapturePermissionGranted(intent: Intent) {
        startInForeground(includeMediaProjection = true)

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            overlayController?.showPanel(
                isLoading = false,
                feedbackMessage = "Não foi possível obter autorização de captura de tela.",
            )
            return
        }

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        if (projectionManager == null) {
            overlayController?.showPanel(
                isLoading = false,
                feedbackMessage = "Serviço de captura indisponível neste dispositivo.",
            )
            return
        }

        releaseMediaProjection(stopProjection = true)

        val projection = runCatching {
            projectionManager.getMediaProjection(resultCode, resultData)
        }.getOrNull()
        if (projection == null) {
            overlayController?.showPanel(
                isLoading = false,
                feedbackMessage = "Falha ao inicializar MediaProjection. Tente novamente.",
            )
            return
        }

        projection.registerCallback(mediaProjectionCallback, mainHandler)
        mediaProjection = projection
        appContainer.assistantStateRepository.setRunning(true)
        openRegionSelector()
    }

    private fun openRegionSelector() {
        val attachResult = runCatching {
            overlayController?.showRegionSelector(
                onRegionSelected = { selectedRect ->
                    captureAndRecognizeRegion(selectedRect)
                },
                onCancelled = {
                    overlayController?.showPanel(
                        isLoading = false,
                        feedbackMessage = null,
                    )
                },
            )
        }

        if (attachResult.isFailure) {
            overlayController?.showPanel(
                isLoading = false,
                feedbackMessage = "Não foi possível abrir o seletor de região.",
            )
        }
    }

    private fun captureAndRecognizeRegion(selectedRect: Rect) {
        activeCaptureJob?.cancel()
        activeCaptureJob = serviceScope.launch {
            val projection = mediaProjection
            if (projection == null) {
                overlayController?.showPanel(
                    isLoading = false,
                    feedbackMessage = "Sessão de captura encerrada. Toque em \"Capturar trecho\" novamente.",
                )
                return@launch
            }

            delay(CAPTURE_SETTLE_DELAY_MS)

            val capturer = screenCapturer ?: ScreenCapturer(this@FloatingAssistantService).also {
                screenCapturer = it
            }

            val croppedBitmapResult = runCatching {
                capturer.captureCroppedRegion(
                    mediaProjection = projection,
                    selectionRect = selectedRect,
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                releaseMediaProjection(stopProjection = true)
            }

            val croppedBitmap = croppedBitmapResult.getOrElse { error ->
                val message = when (error) {
                    is SecurityException -> {
                        releaseMediaProjection(stopProjection = true)
                        "Sessão de captura expirada pelo sistema. Toque em \"Capturar trecho\" para renovar."
                    }

                    is TimeoutCancellationException ->
                        "Não foi possível capturar este app (pode estar protegido contra captura de tela/DRM)."

                    is OutOfMemoryError -> {
                        releaseOcrEngine("OOM_capture")
                        appContainer.mangaAiTutor.resetSession()
                        "Memória baixa no aparelho. Tente selecionar uma área menor."
                    }

                    else ->
                        "Não foi possível capturar a tela (${error.javaClass.simpleName}). Tente novamente."
                }
                Log.w(TAG, "Falha na captura de tela", error)
                overlayController?.showPanel(
                    isLoading = false,
                    feedbackMessage = message,
                )
                return@launch
            }

            overlayController?.showPanel(
                isLoading = true,
                loadingMessage = getString(R.string.overlay_panel_loading_ocr),
            )

            val engine = ocrEngine ?: MlKitOcrEngine().also { ocrEngine = it }
            val ocrResult = try {
                runCatching {
                    withContext(Dispatchers.Default) {
                        engine.recognizeAndRecycle(croppedBitmap)
                    }
                }
            } finally {
                if (!croppedBitmap.isRecycled) {
                    croppedBitmap.recycle()
                }
            }

            ocrResult.onSuccess { result ->
                if (result.isEmpty) {
                    overlayController?.showPanel(
                        isLoading = false,
                        feedbackMessage = "Nenhum texto encontrado nessa área. Tente selecionar o balão com um pouco mais de margem.",
                    )
                } else {
                    appContainer.mangaAiTutor.resetSession()
                    overlayController?.showPanel(
                        isLoading = false,
                        extractedText = result.normalizedText,
                        chatMessages = emptyList(),
                        feedbackMessage = null,
                    )
                }
            }.onFailure { error ->
                if (error is OutOfMemoryError) {
                    releaseOcrEngine("OOM_ocr")
                }
                Log.w(TAG, "Falha no ML Kit OCR", error)
                overlayController?.showPanel(
                    isLoading = false,
                    feedbackMessage = if (error is OutOfMemoryError) {
                        "Memória insuficiente para processar o OCR. Feche apps em segundo plano ou selecione uma área menor."
                    } else {
                        "Erro ao executar OCR (${error.javaClass.simpleName}). Tente novamente."
                    },
                )
            }
        }
    }

    private fun releaseOcrEngine(reason: String) {
        val current = ocrEngine ?: return
        ocrEngine = null
        current.close()
        Log.i(TAG, "MlKitOcrEngine liberado para economizar RAM ($reason).")
    }

    private fun releaseMediaProjection(stopProjection: Boolean) {
        val current = mediaProjection ?: return
        mediaProjection = null
        runCatching { current.unregisterCallback(mediaProjectionCallback) }
        if (stopProjection) {
            runCatching { current.stop() }
        }
    }

    private fun startInForeground(includeMediaProjection: Boolean) {
        val notification = notificationHelper.buildForegroundNotification()
        val serviceType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && includeMediaProjection ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE

            includeMediaProjection ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION

            else -> 0
        }
        ServiceCompat.startForeground(
            this,
            AssistantNotificationHelper.NOTIFICATION_ID,
            notification,
            serviceType,
        )
    }

    private fun stopAssistantAndSelf() {
        activeAiJob?.cancel()
        activeCaptureJob?.cancel()
        appContainer.mangaAiTutor.resetSession()
        releaseMediaProjection(stopProjection = true)
        overlayController?.detachAll()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "FloatingAssistantSvc"
        private const val ACTION_START = "com.mangaenglish.assistant.action.START_FLOATING"
        private const val ACTION_STOP = "com.mangaenglish.assistant.action.STOP_FLOATING"
        private const val ACTION_CAPTURE_GRANTED = "com.mangaenglish.assistant.action.CAPTURE_GRANTED"
        private const val ACTION_CAPTURE_DENIED = "com.mangaenglish.assistant.action.CAPTURE_DENIED"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val CAPTURE_SETTLE_DELAY_MS = 140L

        fun createStartIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_START
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_STOP
            }

        fun createCaptureGrantedIntent(
            context: Context,
            resultCode: Int,
            resultData: Intent,
        ): Intent = Intent(context, FloatingAssistantService::class.java).apply {
            action = ACTION_CAPTURE_GRANTED
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, resultData)
        }

        fun createCaptureDeniedIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_CAPTURE_DENIED
            }
    }
}
