package com.mangaenglish.assistant.domain.ocr

data class OcrResult(
    val rawText: String,
    val normalizedText: String,
    val blockCount: Int,
) {
    val isEmpty: Boolean
        get() = normalizedText.isBlank()
}
