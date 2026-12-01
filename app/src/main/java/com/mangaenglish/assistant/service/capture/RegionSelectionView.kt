package com.mangaenglish.assistant.service.capture

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * View nativa leve para seleção de retângulo sobre a tela do leitor de mangá.
 * Desenha o recorte usando 4 retângulos externos (sem saveLayer/PorterDuff)
 * para manter consumo mínimo de GPU/RAM no Moto E20.
 */
class RegionSelectionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onRegionSelected: ((Rect) -> Unit)? = null
    var onSelectionTooSmall: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val minSelectionPx = (MIN_SELECTION_DP * density).roundToInt()

    private val scrimPaint = Paint().apply {
        color = Color.parseColor("#88000000")
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7FA6FF")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val innerHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B3FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }

    private val drawRect = RectF()
    private var hasActiveSelection = false

    private var startViewX = 0f
    private var startViewY = 0f
    private var startRawX = 0f
    private var startRawY = 0f
    private var endRawX = 0f
    private var endRawY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()

        if (!hasActiveSelection || drawRect.isEmpty) {
            canvas.drawRect(0f, 0f, w, h, scrimPaint)
            return
        }

        // 4 retângulos ao redor da área selecionada (zero alocação e sem offscreen buffer)
        canvas.drawRect(0f, 0f, w, drawRect.top, scrimPaint)
        canvas.drawRect(0f, drawRect.bottom, w, h, scrimPaint)
        canvas.drawRect(0f, drawRect.top, drawRect.left, drawRect.bottom, scrimPaint)
        canvas.drawRect(drawRect.right, drawRect.top, w, drawRect.bottom, scrimPaint)

        canvas.drawRect(drawRect, borderPaint)
        canvas.drawRect(
            drawRect.left + density,
            drawRect.top + density,
            drawRect.right - density,
            drawRect.bottom - density,
            innerHighlightPaint,
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startViewX = event.x
                startViewY = event.y
                startRawX = event.rawX
                startRawY = event.rawY
                endRawX = event.rawX
                endRawY = event.rawY
                drawRect.set(startViewX, startViewY, startViewX, startViewY)
                hasActiveSelection = true
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!hasActiveSelection) return false
                endRawX = event.rawX
                endRawY = event.rawY
                drawRect.set(
                    min(startViewX, event.x),
                    min(startViewY, event.y),
                    max(startViewX, event.x),
                    max(startViewY, event.y),
                )
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!hasActiveSelection) return false
                endRawX = event.rawX
                endRawY = event.rawY
                val rawRect = Rect(
                    min(startRawX, endRawX).roundToInt(),
                    min(startRawY, endRawY).roundToInt(),
                    max(startRawX, endRawX).roundToInt(),
                    max(startRawY, endRawY).roundToInt(),
                )
                hasActiveSelection = false
                drawRect.setEmpty()
                invalidate()

                if (rawRect.width() < minSelectionPx || rawRect.height() < minSelectionPx) {
                    onSelectionTooSmall?.invoke()
                } else {
                    onRegionSelected?.invoke(rawRect)
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                hasActiveSelection = false
                drawRect.setEmpty()
                invalidate()
                return true
            }

            else -> return super.onTouchEvent(event)
        }
    }

    companion object {
        private const val MIN_SELECTION_DP = 24
    }
}
