package com.mangaenglish.assistant.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class MangaTextNormalizerTest {

    @Test
    fun normalizeSingleBlock_replacesLineBreaksWithSingleSpaces() {
        val input = "WAIT A\nSECOND!\nI CAN\nEXPLAIN!"
        val expected = "WAIT A SECOND! I CAN EXPLAIN!"

        assertEquals(expected, MangaTextNormalizer.normalizeSingleBlock(input))
    }

    @Test
    fun normalizeSingleBlock_rejoinsHyphenatedWordsAcrossLines() {
        val input = "This is some-\nthing really\nimpor-\ntant."
        val expected = "This is something really important."

        assertEquals(expected, MangaTextNormalizer.normalizeSingleBlock(input))
    }

    @Test
    fun normalizeBlocks_preservesSeparationBetweenDistinctSpeechBubbles() {
        val blocks = listOf(
            "HEY!\nSTOP\nRIGHT THERE!",
            "   ",
            "I WON'T\nLET YOU\nESCAPE!",
        )
        val expected = "HEY! STOP RIGHT THERE!\n\nI WON'T LET YOU ESCAPE!"

        assertEquals(expected, MangaTextNormalizer.normalizeBlocks(blocks))
    }
}
