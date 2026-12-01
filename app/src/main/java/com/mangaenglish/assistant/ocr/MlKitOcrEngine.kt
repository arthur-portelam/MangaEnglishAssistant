package com.mangaenglish.assistant.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mangaenglish.assistant.domain.ocr.OcrResult
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Motor de OCR usando Google ML Kit Text Recognition v2 (modelo bundled offline).
 * Sempre recicla o [Bitmap] recortado após o processamento para economizar RAM no Moto E20.
 */
class MlKitOcrEngine : Closeable {

    private val recognizer: TextRecognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeAndRecycle(croppedBitmap: Bitmap): OcrResult {
        try {
            val inputImage = InputImage.fromBitmap(croppedBitmap, 0)
            val visionText = awaitTextRecognition(inputImage)
            val blockTexts = visionText.textBlocks.map { it.text }
            val normalized = MangaTextNormalizer.normalizeBlocks(blockTexts)
            return OcrResult(
                rawText = visionText.text,
                normalizedText = normalized,
                blockCount = visionText.textBlocks.size,
            )
        } finally {
            if (!croppedBitmap.isRecycled) {
                croppedBitmap.recycle()
            }
        }
    }

    private suspend fun awaitTextRecognition(inputImage: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
                .addOnCanceledListener {
                    if (continuation.isActive) {
                        continuation.cancel()
                    }
                }
        }

    override fun close() {
        runCatching { recognizer.close() }
    }
}
