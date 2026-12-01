package com.mangaenglish.assistant.service.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Captura um único frame via [MediaProjection] + [ImageReader], recorta imediatamente
 * para [selectionRect] e recicla o [Bitmap] de tela cheia antes de retornar (Regra 2).
 */
internal class ScreenCapturer(
    context: Context,
) {

    private val appContext: Context = context.applicationContext
    private val windowManager: WindowManager = appContext.getSystemService(WindowManager::class.java)

    suspend fun captureCroppedRegion(
        mediaProjection: MediaProjection,
        selectionRect: Rect,
    ): Bitmap = withContext(Dispatchers.Default) {
        val bounds = windowManager.currentWindowMetrics.bounds
        val screenWidth = bounds.width()
        val screenHeight = bounds.height()
        val densityDpi = appContext.resources.displayMetrics.densityDpi

        require(screenWidth > 0 && screenHeight > 0) {
            "Dimensões de tela inválidas: ${screenWidth}x${screenHeight}"
        }

        val handlerThread = HandlerThread("MangaScreenCapture").apply { start() }
        val handler = Handler(handlerThread.looper)
        val imageReader = ImageReader.newInstance(
            screenWidth,
            screenHeight,
            PixelFormat.RGBA_8888,
            MAX_IMAGES,
        )

        var virtualDisplay: VirtualDisplay? = null
        try {
            withTimeout(CAPTURE_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val handled = AtomicBoolean(false)

                    imageReader.setOnImageAvailableListener(
                        { reader ->
                            if (!handled.compareAndSet(false, true)) return@setOnImageAvailableListener

                            reader.setOnImageAvailableListener(null, null)
                            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
                            if (image == null) {
                                handled.set(false)
                                return@setOnImageAvailableListener
                            }

                            try {
                                val cropped = cropAndRecycleFullFrame(
                                    image = image,
                                    screenWidth = screenWidth,
                                    screenHeight = screenHeight,
                                    selectionRect = selectionRect,
                                )
                                if (continuation.isActive) {
                                    continuation.resume(cropped)
                                } else if (!cropped.isRecycled) {
                                    cropped.recycle()
                                }
                            } catch (t: Throwable) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(t)
                                }
                            } finally {
                                runCatching { image.close() }
                            }
                        },
                        handler,
                    )

                    virtualDisplay = mediaProjection.createVirtualDisplay(
                        VIRTUAL_DISPLAY_NAME,
                        screenWidth,
                        screenHeight,
                        densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        imageReader.surface,
                        null,
                        handler,
                    )

                    continuation.invokeOnCancellation {
                        imageReader.setOnImageAvailableListener(null, null)
                    }
                }
            }
        } finally {
            imageReader.setOnImageAvailableListener(null, null)
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader.close() }
            handlerThread.quitSafely()
        }
    }

    private fun cropAndRecycleFullFrame(
        image: Image,
        screenWidth: Int,
        screenHeight: Int,
        selectionRect: Rect,
    ): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * screenWidth
        val paddedWidth = screenWidth + rowPadding / pixelStride

        val fullBitmap = Bitmap.createBitmap(
            paddedWidth,
            screenHeight,
            Bitmap.Config.ARGB_8888,
        )

        val croppedBitmap = try {
            fullBitmap.copyPixelsFromBuffer(buffer)

            val clamped = clampSelectionRect(selectionRect, screenWidth, screenHeight)
            Bitmap.createBitmap(
                fullBitmap,
                clamped.left,
                clamped.top,
                clamped.width(),
                clamped.height(),
            )
        } finally {
            // Regra 2: liberar imediatamente o Bitmap de tela cheia antes de enviar o recorte ao OCR.
            if (!fullBitmap.isRecycled) {
                fullBitmap.recycle()
            }
        }

        return downscaleIfOversized(croppedBitmap)
    }

    private fun downscaleIfOversized(source: Bitmap): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= MAX_OCR_DIMENSION_PX) return source

        val scale = MAX_OCR_DIMENSION_PX.toFloat() / maxSide.toFloat()
        val targetWidth = (source.width * scale).toInt().coerceAtLeast(MIN_CROP_PX)
        val targetHeight = (source.height * scale).toInt().coerceAtLeast(MIN_CROP_PX)

        val scaled = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
        if (scaled !== source && !source.isRecycled) {
            source.recycle()
        }
        return scaled
    }

    private fun clampSelectionRect(rect: Rect, maxWidth: Int, maxHeight: Int): Rect {
        val left = rect.left.coerceIn(0, (maxWidth - MIN_CROP_PX).coerceAtLeast(0))
        val top = rect.top.coerceIn(0, (maxHeight - MIN_CROP_PX).coerceAtLeast(0))
        val right = rect.right.coerceIn(left + MIN_CROP_PX, maxWidth)
        val bottom = rect.bottom.coerceIn(top + MIN_CROP_PX, maxHeight)
        return Rect(left, top, right, bottom)
    }

    companion object {
        private const val VIRTUAL_DISPLAY_NAME = "MangaEnglishCapture"
        private const val MAX_IMAGES = 2
        private const val CAPTURE_TIMEOUT_MS = 3_500L
        private const val MIN_CROP_PX = 8
        private const val MAX_OCR_DIMENSION_PX = 1280
    }
}
