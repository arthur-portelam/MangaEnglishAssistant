package com.mangaenglish.assistant.ocr

/**
 * Pré-processamento de texto OCR extraído de balões de mangá (Regra 4.5).
 * Normaliza quebras de linha (\n) dentro do mesmo bloco para espaços simples,
 * preservando a separação entre blocos distintos para facilitar a leitura pelo LLM.
 */
object MangaTextNormalizer {

    private val HYPHENATED_LINE_BREAK = Regex("([A-Za-z])-\\s*\\n\\s*([A-Za-z])")
    private val MULTIPLE_SPACES = Regex("[ \\t]{2,}")

    fun normalizeBlocks(blocks: List<String>): String {
        return blocks
            .map(::normalizeSingleBlock)
            .filter { it.isNotEmpty() }
            .joinToString(separator = "\n\n")
    }

    fun normalizeSingleBlock(blockText: String): String {
        if (blockText.isBlank()) return ""

        return blockText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(HYPHENATED_LINE_BREAK, "$1$2")
            .replace("\n", " ")
            .replace(MULTIPLE_SPACES, " ")
            .trim()
    }
}
