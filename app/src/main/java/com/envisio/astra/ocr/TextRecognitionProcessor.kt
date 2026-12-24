package com.envisio.astra.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import com.envisio.astra.core.config.AppConfig
import com.envisio.astra.core.logging.AppLogger
import com.envisio.astra.data.model.OcrBlock
import com.envisio.astra.data.model.OcrResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

class TextRecognitionProcessor {

    private val languageProvider: () -> String
    private val recognizers = mutableMapOf<String, TextRecognizer>()

    constructor(config: AppConfig) {
        this.languageProvider = { config.ocrLanguage }
    }

    /** Kept for unit tests and callers that do not need language selection. */
    constructor() : this({ AppConfig.OCR_LATIN })

    private constructor(languageProvider: () -> String) {
        this.languageProvider = languageProvider
    }

    suspend fun processImage(
        bitmap: Bitmap,
        timeoutMs: Long = 10000L
    ): OcrResult = withContext(Dispatchers.Default) {
        val startTime = System.currentTimeMillis()
        AppLogger.i(TAG, "Starting OCR processing for image (${bitmap.width}x${bitmap.height})")

        try {
            val preparedBitmap = preprocessBitmap(bitmap)
            val inputImage = InputImage.fromBitmap(preparedBitmap, 0)
            val mlKitText = try {
                withTimeout(timeoutMs) {
                    recognizeTextSuspend(inputImage)
                }
            } finally {
                preparedBitmap.recycle()
            }

            val blocks = parseBlocks(mlKitText)
            val fullText = buildFullText(blocks)
            val duration = System.currentTimeMillis() - startTime

            AppLogger.i(
                TAG,
                "OCR completed in ${duration}ms. Extracted ${blocks.size} blocks, total char count: ${fullText.length}"
            )

            OcrResult(
                fullText = fullText,
                blocks = blocks,
                isEmpty = fullText.isBlank()
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "OCR processing failed", e)
            OcrResult(
                fullText = "",
                blocks = emptyList(),
                isEmpty = true
            )
        } finally {
            // The captured bitmap belongs to the service; the enhanced copy is
            // owned here and must be released after ML Kit finishes.
        }
    }

    private suspend fun recognizeTextSuspend(image: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
        recognizerFor(languageProvider()).process(image)
                .addOnSuccessListener { text ->
                    if (continuation.isActive) {
                        continuation.resume(text)
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }

    private fun parseBlocks(mlKitText: Text): List<OcrBlock> {
        return mlKitText.textBlocks
            .sortedWith { first, second ->
                val firstBox = first.boundingBox
                val secondBox = second.boundingBox
                if (firstBox == null || secondBox == null) {
                    (firstBox?.top ?: Int.MAX_VALUE).compareTo(secondBox?.top ?: Int.MAX_VALUE)
                } else {
                    // Treat blocks with overlapping vertical bands as one row,
                    // then read that row from left to right. This avoids
                    // interleaving columns when a page has uneven block heights.
                    val rowTolerance = maxOf(firstBox.height(), secondBox.height()) / 2
                    if (abs(firstBox.top - secondBox.top) <= rowTolerance) {
                        firstBox.left.compareTo(secondBox.left)
                    } else {
                        firstBox.top.compareTo(secondBox.top)
                    }
                }
            }
            .map { textBlock ->
                val lines = textBlock.lines.map { normalizeLine(it.text) }
                val blockText = lines.joinToString("\n")
                OcrBlock(
                    text = blockText,
                    boundingBox = textBlock.boundingBox,
                    lines = lines
                )
            }
    }

    private fun buildFullText(blocks: List<OcrBlock>): String {
        return blocks.joinToString("\n\n") { it.text }.trim()
    }

    private fun recognizerFor(language: String): TextRecognizer {
        return recognizers.getOrPut(language) {
            when (language) {
                AppConfig.OCR_CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                AppConfig.OCR_DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                AppConfig.OCR_JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
                AppConfig.OCR_KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                else -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            }
        }
    }

    private fun preprocessBitmap(source: Bitmap): Bitmap {
        val maxDimension = maxOf(source.width, source.height)
        // Screen captures already have high pixel density. Upscaling them to
        // 3200px made OCR noticeably slower while rarely improving results.
        // Keep a modest boost for small captures and cap the working image.
        val scale = when {
            maxDimension < 1200 -> 1.35f
            maxDimension < 2000 -> 1.15f
            else -> 1f
        }
        val width = (source.width * scale).toInt().coerceAtMost(2400)
        val height = (source.height * scale).toInt().coerceAtMost(2400)
        val prepared = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(prepared)
        val matrix = ColorMatrix().apply {
            setSaturation(0f)
            val contrast = 1.18f
            val translate = (-0.5f * contrast + 0.5f) * 255f
            postConcat(ColorMatrix(floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, null, Rect(0, 0, width, height), paint)
        return prepared
    }

    fun normalizeLine(line: String): String {
        return line.replace(Regex("[ \\t]+"), " ").trim()
    }

    fun close() {
        try {
            recognizers.values.forEach { it.close() }
            recognizers.clear()
            AppLogger.i(TAG, "TextRecognizer closed.")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error closing TextRecognizer", e)
        }
    }

    companion object {
        private const val TAG = "TextRecognitionProcessor"
    }
}
