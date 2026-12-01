package com.mangaenglish.assistant.service

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.mangaenglish.assistant.R
import com.mangaenglish.assistant.databinding.OverlayBubbleBinding
import com.mangaenglish.assistant.databinding.OverlayPanelBinding
import com.mangaenglish.assistant.databinding.OverlayRegionSelectorBinding
import com.mangaenglish.assistant.domain.ai.AiChatMessage
import com.mangaenglish.assistant.domain.ai.StudyMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Gerencia as Views nativas (XML + ViewBinding) adicionadas ao [WindowManager]:
 * bolha flutuante, painel expandido (revisão de OCR + modos IA + chat contextual)
 * e overlay de seleção de região.
 * Mantém baixo consumo de RAM e limpa todos os listeners/referências em [detachAll].
 */
internal class OverlayWindowController(
    serviceContext: Context,
    private val onExpandedChanged: (Boolean) -> Unit,
    private val onCaptureRequested: () -> Unit,
    private val onStudyModeRequested: (excerpt: String, mode: StudyMode) -> Unit,
    private val onFollowUpRequested: (question: String) -> Unit,
    private val onSaveVocabularyRequested: (excerpt: String, explanation: String) -> Unit,
    private val onClearSessionRequested: () -> Unit,
    private val onStopRequested: () -> Unit,
) {

    private val themedContext = ContextThemeWrapper(serviceContext, R.style.Theme_MangaEnglishAssistant)
    private val layoutInflater = LayoutInflater.from(themedContext)
    private val windowManager = serviceContext.getSystemService(WindowManager::class.java)
    private val clipboardManager = serviceContext.getSystemService(ClipboardManager::class.java)
    private val touchSlop = ViewConfiguration.get(themedContext).scaledTouchSlop

    private var bubbleBinding: OverlayBubbleBinding? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var panelBinding: OverlayPanelBinding? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var selectorBinding: OverlayRegionSelectorBinding? = null

    private var savedBubbleX: Int? = null
    private var savedBubbleY: Int? = null
    private var lastReviewedText: String = ""
    private var lastChatMessages: List<AiChatMessage> = emptyList()

    fun showBubble() {
        detachRegionSelector()
        detachPanel()

        if (bubbleBinding?.root?.isAttachedToWindow == true) {
            onExpandedChanged(false)
            return
        }

        val binding = OverlayBubbleBinding.inflate(layoutInflater)
        val bounds = currentScreenBounds()
        val bubbleTotalPx = dpToPx(BUBBLE_TOTAL_DP)
        val marginPx = dpToPx(EDGE_MARGIN_DP)

        val defaultX = (bounds.width() - bubbleTotalPx - marginPx).coerceAtLeast(marginPx)
        val defaultY = dpToPx(INITIAL_TOP_DP)

        val params = createOverlayParams(
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            x = clampX(savedBubbleX ?: defaultX, bubbleTotalPx, bounds.width()),
            y = clampY(savedBubbleY ?: defaultY, bubbleTotalPx, bounds.height()),
        )

        setupBubbleTouchBehavior(binding, params)

        windowManager.addView(binding.root, params)
        bubbleBinding = binding
        bubbleParams = params
        savedBubbleX = params.x
        savedBubbleY = params.y
        onExpandedChanged(false)
    }

    fun showPanel(
        isLoading: Boolean = false,
        loadingMessage: String? = null,
        extractedText: String? = null,
        chatMessages: List<AiChatMessage>? = null,
        feedbackMessage: String? = null,
        clearFollowUpInput: Boolean = false,
    ) {
        detachRegionSelector()
        detachBubble()

        if (extractedText != null) {
            lastReviewedText = extractedText
        }
        if (chatMessages != null) {
            lastChatMessages = chatMessages
        }

        val binding = panelBinding?.takeIf { it.root.isAttachedToWindow } ?: run {
            val inflated = OverlayPanelBinding.inflate(layoutInflater)
            val bounds = currentScreenBounds()
            val panelWidthPx = dpToPx(PANEL_WIDTH_DP)
            val initialX = ((bounds.width() - panelWidthPx) / 2).coerceAtLeast(dpToPx(EDGE_MARGIN_DP))
            val initialY = dpToPx(PANEL_TOP_DP)

            val shouldBeFocusable = lastReviewedText.isNotEmpty() || lastChatMessages.isNotEmpty()
            val params = createPanelParams(
                focusable = shouldBeFocusable,
                x = initialX,
                y = initialY,
            )

            setupPanelInteractions(inflated, params)
            windowManager.addView(inflated.root, params)
            panelBinding = inflated
            panelParams = params
            inflated
        }

        if (clearFollowUpInput) {
            binding.followUpEditText.setText("")
        }

        renderPanelState(
            binding = binding,
            isLoading = isLoading,
            loadingMessage = loadingMessage,
            feedbackMessage = feedbackMessage,
        )
        onExpandedChanged(true)
    }

    fun showRegionSelector(
        onRegionSelected: (Rect) -> Unit,
        onCancelled: () -> Unit,
    ) {
        detachAll()

        val binding = OverlayRegionSelectorBinding.inflate(layoutInflater)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        binding.regionSelectionView.onSelectionTooSmall = {
            binding.selectorHintText.setText(R.string.overlay_selector_too_small)
        }
        binding.regionSelectionView.onRegionSelected = { rect ->
            detachRegionSelector()
            onRegionSelected(rect)
        }
        binding.cancelSelectionButton.setOnClickListener {
            detachRegionSelector()
            onCancelled()
        }

        windowManager.addView(binding.root, params)
        selectorBinding = binding
        onExpandedChanged(false)
    }

    fun hideAllTemporarily() {
        detachRegionSelector()
        detachBubble()
        detachPanel()
    }

    fun onConfigurationChanged() {
        val bounds = currentScreenBounds()

        val bubble = bubbleBinding?.root
        val bParams = bubbleParams
        if (bubble != null && bParams != null && bubble.isAttachedToWindow) {
            val width = bubble.width.takeIf { it > 0 } ?: dpToPx(BUBBLE_TOTAL_DP)
            val height = bubble.height.takeIf { it > 0 } ?: dpToPx(BUBBLE_TOTAL_DP)
            bParams.x = snapToHorizontalEdge(bParams.x, width, bounds.width())
            bParams.y = clampY(bParams.y, height, bounds.height())
            savedBubbleX = bParams.x
            savedBubbleY = bParams.y
            runCatching { windowManager.updateViewLayout(bubble, bParams) }
        }

        val panel = panelBinding?.root
        val pParams = panelParams
        if (panel != null && pParams != null && panel.isAttachedToWindow) {
            val width = panel.width.takeIf { it > 0 } ?: dpToPx(PANEL_WIDTH_DP)
            val height = panel.height.takeIf { it > 0 } ?: dpToPx(PANEL_FALLBACK_HEIGHT_DP)
            pParams.x = clampX(pParams.x, width, bounds.width())
            pParams.y = clampY(pParams.y, height, bounds.height())
            runCatching { windowManager.updateViewLayout(panel, pParams) }
        }
    }

    fun detachAll() {
        detachRegionSelector()
        detachBubble()
        detachPanel()
    }

    private fun renderPanelState(
        binding: OverlayPanelBinding,
        isLoading: Boolean,
        loadingMessage: String?,
        feedbackMessage: String?,
    ) {
        binding.loadingRow.visibility = if (isLoading) View.VISIBLE else View.GONE
        if (loadingMessage != null) {
            binding.loadingMessageText.text = loadingMessage
        }

        setActionEnabled(binding.captureButton, !isLoading)
        setActionEnabled(binding.understandModeButton, !isLoading)
        setActionEnabled(binding.translateModeButton, !isLoading)
        setActionEnabled(binding.learnModeButton, !isLoading)
        setActionEnabled(binding.saveVocabularyButton, !isLoading)
        setActionEnabled(binding.sendFollowUpButton, !isLoading)

        if (!feedbackMessage.isNullOrBlank()) {
            binding.panelFeedbackText.text = feedbackMessage
            binding.panelFeedbackText.visibility = View.VISIBLE
        } else {
            binding.panelFeedbackText.visibility = View.GONE
        }

        val hasText = lastReviewedText.isNotEmpty()
        binding.ocrReviewContainer.visibility = if (hasText) View.VISIBLE else View.GONE
        binding.panelStatusText.visibility = if (hasText || lastChatMessages.isNotEmpty()) View.GONE else View.VISIBLE

        if (hasText && binding.ocrResultEditText.text.toString() != lastReviewedText) {
            binding.ocrResultEditText.setText(lastReviewedText)
            binding.ocrResultEditText.setSelection(lastReviewedText.length)
        }

        val hasChat = lastChatMessages.isNotEmpty()
        binding.aiChatContainer.visibility = if (hasChat) View.VISIBLE else View.GONE
        if (hasChat) {
            renderChatMessages(binding, lastChatMessages)
        } else {
            binding.aiMessagesList.removeAllViews()
        }

        updatePanelFocusability(focusable = hasText || hasChat)
    }

    private fun renderChatMessages(
        binding: OverlayPanelBinding,
        messages: List<AiChatMessage>,
    ) {
        val container = binding.aiMessagesList
        container.removeAllViews()

        val padH = dpToPx(10)
        val padV = dpToPx(8)
        val gap = dpToPx(6)

        messages.forEach { message ->
            val isUser = message.sender == AiChatMessage.Sender.USER
            val textView = TextView(themedContext).apply {
                setPadding(padH, padV, padH, padV)
                textSize = 12.5f
                setLineSpacing(2f, 1.0f)
                setTextColor(if (isUser) Color.parseColor("#001945") else Color.parseColor("#1A1C20"))
                setBackgroundResource(if (isUser) R.drawable.bg_chat_user else R.drawable.bg_chat_assistant)
                text = formatMessageText(message)
            }

            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = gap
                if (isUser) {
                    marginStart = dpToPx(24)
                } else {
                    marginEnd = dpToPx(8)
                }
            }

            container.addView(textView, lp)
        }

        binding.aiChatScrollView.post {
            binding.aiChatScrollView.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun formatMessageText(message: AiChatMessage): CharSequence {
        val badge = message.badge
        if (badge.isNullOrBlank()) return message.text

        val prefix = "[$badge]\n"
        return SpannableStringBuilder(prefix).apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(
                ForegroundColorSpan(Color.parseColor("#2F4F8F")),
                0,
                prefix.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            append(message.text)
        }
    }

    private fun setActionEnabled(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        view.alpha = if (enabled) 1f else 0.5f
    }

    private fun updatePanelFocusability(focusable: Boolean) {
        val root = panelBinding?.root ?: return
        val params = panelParams ?: return
        if (!root.isAttachedToWindow) return

        val desiredFlags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }

        if (params.flags != desiredFlags) {
            params.flags = desiredFlags
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupBubbleTouchBehavior(
        binding: OverlayBubbleBinding,
        params: WindowManager.LayoutParams,
    ) {
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var isDragging = false

        binding.bubbleButton.setOnTouchListener { view, event ->
            val root = binding.root
            if (!root.isAttachedToWindow) return@setOnTouchListener false

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - downRawX).roundToInt()
                    val deltaY = (event.rawY - downRawY).roundToInt()

                    if (!isDragging && (abs(deltaX) > touchSlop || abs(deltaY) > touchSlop)) {
                        isDragging = true
                    }

                    if (isDragging) {
                        val bounds = currentScreenBounds()
                        val viewWidth = root.width.takeIf { it > 0 } ?: dpToPx(BUBBLE_TOTAL_DP)
                        val viewHeight = root.height.takeIf { it > 0 } ?: dpToPx(BUBBLE_TOTAL_DP)
                        params.x = clampX(initialX + deltaX, viewWidth, bounds.width())
                        params.y = clampY(initialY + deltaY, viewHeight, bounds.height())
                        savedBubbleX = params.x
                        savedBubbleY = params.y
                        runCatching { windowManager.updateViewLayout(root, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        val bounds = currentScreenBounds()
                        val viewWidth = root.width.takeIf { it > 0 } ?: dpToPx(BUBBLE_TOTAL_DP)
                        params.x = snapToHorizontalEdge(params.x, viewWidth, bounds.width())
                        savedBubbleX = params.x
                        savedBubbleY = params.y
                        runCatching { windowManager.updateViewLayout(root, params) }
                    } else {
                        view.performClick()
                        showPanel()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    true
                }

                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPanelInteractions(
        binding: OverlayPanelBinding,
        params: WindowManager.LayoutParams,
    ) {
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f

        binding.panelHeader.setOnTouchListener { _, event ->
            val root = binding.root
            if (!root.isAttachedToWindow) return@setOnTouchListener false

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - downRawX).roundToInt()
                    val deltaY = (event.rawY - downRawY).roundToInt()
                    val bounds = currentScreenBounds()
                    val width = root.width.takeIf { it > 0 } ?: dpToPx(PANEL_WIDTH_DP)
                    val height = root.height.takeIf { it > 0 } ?: dpToPx(PANEL_FALLBACK_HEIGHT_DP)
                    params.x = clampX(initialX + deltaX, width, bounds.width())
                    params.y = clampY(initialY + deltaY, height, bounds.height())
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }

                else -> false
            }
        }

        binding.understandModeButton.setOnClickListener {
            triggerStudyMode(binding, StudyMode.UNDERSTAND)
        }
        binding.translateModeButton.setOnClickListener {
            triggerStudyMode(binding, StudyMode.TRANSLATE)
        }
        binding.learnModeButton.setOnClickListener {
            triggerStudyMode(binding, StudyMode.LEARN)
        }

        binding.saveVocabularyButton.setOnClickListener {
            val currentText = binding.ocrResultEditText.text.toString().trim()
            val latestExplanation = lastChatMessages
                .lastOrNull { it.sender == AiChatMessage.Sender.ASSISTANT }
                ?.text
                .orEmpty()
            if (currentText.isNotEmpty() && latestExplanation.isNotEmpty()) {
                onSaveVocabularyRequested(currentText, latestExplanation)
            }
        }

        binding.sendFollowUpButton.setOnClickListener {
            submitFollowUp(binding)
        }
        binding.followUpEditText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitFollowUp(binding)
                true
            } else {
                false
            }
        }

        binding.captureButton.setOnClickListener {
            lastReviewedText = binding.ocrResultEditText.text.toString().trim()
            onCaptureRequested()
        }

        binding.copyTextButton.setOnClickListener {
            val currentText = binding.ocrResultEditText.text.toString().trim()
            lastReviewedText = currentText
            if (currentText.isNotEmpty()) {
                clipboardManager?.setPrimaryClip(ClipData.newPlainText("Manga OCR", currentText))
                binding.panelFeedbackText.setText(R.string.overlay_panel_copied_feedback)
                binding.panelFeedbackText.visibility = View.VISIBLE
            }
        }

        binding.clearTextButton.setOnClickListener {
            lastReviewedText = ""
            lastChatMessages = emptyList()
            binding.ocrResultEditText.setText("")
            binding.followUpEditText.setText("")
            onClearSessionRequested()
            renderPanelState(
                binding = binding,
                isLoading = false,
                loadingMessage = null,
                feedbackMessage = null,
            )
        }

        binding.minimizeButton.setOnClickListener {
            lastReviewedText = binding.ocrResultEditText.text.toString().trim()
            showBubble()
        }

        binding.stopServiceButton.setOnClickListener {
            onStopRequested()
        }
    }

    private fun triggerStudyMode(binding: OverlayPanelBinding, mode: StudyMode) {
        val currentText = binding.ocrResultEditText.text.toString().trim()
        lastReviewedText = currentText
        onStudyModeRequested(currentText, mode)
    }

    private fun submitFollowUp(binding: OverlayPanelBinding) {
        val question = binding.followUpEditText.text.toString().trim()
        if (question.isEmpty()) return
        onFollowUpRequested(question)
    }

    private fun detachBubble() {
        val binding = bubbleBinding ?: return
        binding.bubbleButton.setOnTouchListener(null)
        binding.bubbleButton.setOnClickListener(null)
        if (binding.root.isAttachedToWindow) {
            runCatching { windowManager.removeViewImmediate(binding.root) }
        }
        bubbleBinding = null
        bubbleParams = null
    }

    private fun detachPanel() {
        val binding = panelBinding ?: return
        binding.panelHeader.setOnTouchListener(null)
        binding.understandModeButton.setOnClickListener(null)
        binding.translateModeButton.setOnClickListener(null)
        binding.learnModeButton.setOnClickListener(null)
        binding.saveVocabularyButton.setOnClickListener(null)
        binding.sendFollowUpButton.setOnClickListener(null)
        binding.followUpEditText.setOnEditorActionListener(null)
        binding.captureButton.setOnClickListener(null)
        binding.copyTextButton.setOnClickListener(null)
        binding.clearTextButton.setOnClickListener(null)
        binding.minimizeButton.setOnClickListener(null)
        binding.stopServiceButton.setOnClickListener(null)
        binding.aiMessagesList.removeAllViews()
        if (binding.root.isAttachedToWindow) {
            runCatching { windowManager.removeViewImmediate(binding.root) }
        }
        panelBinding = null
        panelParams = null
    }

    private fun detachRegionSelector() {
        val binding = selectorBinding ?: return
        binding.regionSelectionView.onRegionSelected = null
        binding.regionSelectionView.onSelectionTooSmall = null
        binding.cancelSelectionButton.setOnClickListener(null)
        if (binding.root.isAttachedToWindow) {
            runCatching { windowManager.removeViewImmediate(binding.root) }
        }
        selectorBinding = null
    }

    private fun createPanelParams(
        focusable: Boolean,
        x: Int,
        y: Int,
    ): WindowManager.LayoutParams {
        val flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        return createOverlayParams(flags = flags, x = x, y = y).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
    }

    private fun createOverlayParams(
        flags: Int,
        x: Int,
        y: Int,
    ): WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
    }

    private fun currentScreenBounds() = windowManager.currentWindowMetrics.bounds

    private fun snapToHorizontalEdge(currentX: Int, viewWidth: Int, screenWidth: Int): Int {
        val marginPx = dpToPx(EDGE_MARGIN_DP)
        val maxX = (screenWidth - viewWidth - marginPx).coerceAtLeast(marginPx)
        val centerX = currentX + viewWidth / 2
        return if (centerX < screenWidth / 2) marginPx else maxX
    }

    private fun clampX(x: Int, viewWidth: Int, screenWidth: Int): Int {
        val marginPx = dpToPx(EDGE_MARGIN_DP)
        val maxX = (screenWidth - viewWidth - marginPx).coerceAtLeast(marginPx)
        return x.coerceIn(marginPx, maxX)
    }

    private fun clampY(y: Int, viewHeight: Int, screenHeight: Int): Int {
        val topMarginPx = dpToPx(TOP_MARGIN_DP)
        val bottomMarginPx = dpToPx(BOTTOM_MARGIN_DP)
        val maxY = (screenHeight - viewHeight - bottomMarginPx).coerceAtLeast(topMarginPx)
        return y.coerceIn(topMarginPx, maxY)
    }

    private fun dpToPx(dp: Int): Int =
        (dp * themedContext.resources.displayMetrics.density).roundToInt()

    companion object {
        private const val BUBBLE_TOTAL_DP = 60
        private const val PANEL_WIDTH_DP = 324
        private const val PANEL_FALLBACK_HEIGHT_DP = 320
        private const val EDGE_MARGIN_DP = 8
        private const val TOP_MARGIN_DP = 24
        private const val BOTTOM_MARGIN_DP = 40
        private const val INITIAL_TOP_DP = 140
        private const val PANEL_TOP_DP = 44
    }
}
