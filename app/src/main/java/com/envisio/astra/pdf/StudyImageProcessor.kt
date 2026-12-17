package com.envisio.astra.pdf

import android.graphics.Bitmap
import com.envisio.astra.ocr.TextRecognitionProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StudyImageProcessor(private val ocrProcessor: TextRecognitionProcessor) {
    suspend fun extract(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        ocrProcessor.processImage(bitmap).fullText.trim()
    }
}
