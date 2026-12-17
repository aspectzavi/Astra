package com.envisio.astra

import com.envisio.astra.ocr.TextRecognitionProcessor
import org.junit.Assert.assertEquals
import org.junit.Test

class TextRecognitionProcessorTest {

    private val processor = TextRecognitionProcessor()

    @Test
    fun normalizeLine_collapsesExcessiveWhitespace() {
        val rawLine = "   Question   1:    What   is    x?   "
        val normalized = processor.normalizeLine(rawLine)

        assertEquals("Question 1: What is x?", normalized)
    }

    @Test
    fun normalizeLine_preservesMathematicalNotation() {
        val mathLine = "f(x) = x^2 + 2x + 1"
        val normalized = processor.normalizeLine(mathLine)

        assertEquals("f(x) = x^2 + 2x + 1", normalized)
    }
}
